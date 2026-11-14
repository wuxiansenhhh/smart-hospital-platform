#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
本地 CPU 验证 ECG 诊断模型
加载训练好的 DualModalModel，对一个样本进行推理
"""

import os
import sys
import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F
from torchvision.models import efficientnet_b2

# ==================== 模型定义（从你的实验代码复制）====================

class MultiScaleConv(nn.Module):
    def __init__(self, in_channels=12, out_channels=64):
        super().__init__()
        self.conv1 = nn.Conv1d(in_channels, out_channels, kernel_size=7, stride=2, padding=3)
        self.conv2 = nn.Conv1d(in_channels, out_channels, kernel_size=15, stride=2, padding=7)
        self.conv3 = nn.Conv1d(in_channels, out_channels, kernel_size=31, stride=2, padding=15)
        self.bn1 = nn.BatchNorm1d(out_channels)
        self.bn2 = nn.BatchNorm1d(out_channels)
        self.bn3 = nn.BatchNorm1d(out_channels)
        self.relu = nn.ReLU(inplace=True)

    def forward(self, x):
        out1 = self.relu(self.bn1(self.conv1(x)))
        out2 = self.relu(self.bn2(self.conv2(x)))
        out3 = self.relu(self.bn3(self.conv3(x)))
        out = torch.cat([out1, out2, out3], dim=1)
        return out

class ResidualConvBlock(nn.Module):
    def __init__(self, in_channels, out_channels, stride=1, dropout=0.2):
        super().__init__()
        self.conv1 = nn.Conv1d(in_channels, out_channels, kernel_size=3, stride=stride, padding=1, bias=False)
        self.bn1 = nn.BatchNorm1d(out_channels)
        self.conv2 = nn.Conv1d(out_channels, out_channels, kernel_size=3, stride=1, padding=1, bias=False)
        self.bn2 = nn.BatchNorm1d(out_channels)
        self.relu = nn.ReLU(inplace=True)
        self.dropout = nn.Dropout(dropout)
        self.shortcut = nn.Sequential()
        if stride != 1 or in_channels != out_channels:
            self.shortcut = nn.Sequential(
                nn.Conv1d(in_channels, out_channels, kernel_size=1, stride=stride, bias=False),
                nn.BatchNorm1d(out_channels)
            )

    def forward(self, x):
        residual = self.shortcut(x)
        out = self.relu(self.bn1(self.conv1(x)))
        out = self.bn2(self.conv2(out))
        out = self.dropout(out)
        out += residual
        out = self.relu(out)
        return out

class TemporalTransformer(nn.Module):
    def __init__(self, d_model=384, nhead=8, num_layers=4, dim_feedforward=1536, dropout=0.2):
        super().__init__()
        self.pos_encoder = nn.Parameter(torch.randn(1, 2500, d_model) * 0.02)
        encoder_layer = nn.TransformerEncoderLayer(d_model=d_model, nhead=nhead, dim_feedforward=dim_feedforward,
                                                    dropout=dropout, activation='gelu', batch_first=True)
        self.transformer = nn.TransformerEncoder(encoder_layer, num_layers=num_layers)

    def forward(self, x):
        x = x + self.pos_encoder
        x = self.transformer(x)
        return x.mean(dim=1)

class BranchS(nn.Module):
    def __init__(self, dropout=0.2):
        super().__init__()
        self.ms_conv = MultiScaleConv(12, 64)
        self.rcb1 = ResidualConvBlock(192, 256, stride=1, dropout=dropout)
        self.rcb2 = ResidualConvBlock(256, 384, stride=1, dropout=dropout)
        self.rcb3 = ResidualConvBlock(384, 384, stride=1, dropout=dropout)
        self.rcb4 = ResidualConvBlock(384, 384, stride=1, dropout=dropout)
        self.transformer = TemporalTransformer(d_model=384, nhead=8, num_layers=4, dropout=dropout)

    def forward(self, x):
        out = self.ms_conv(x)
        out = self.rcb1(out)
        out = self.rcb2(out)
        out = self.rcb3(out)
        out = self.rcb4(out)
        feat_map = out
        out = out.transpose(1, 2)
        feat = self.transformer(out)
        return feat, feat_map

class BranchT(nn.Module):
    def __init__(self):
        super().__init__()
        self.backbone = efficientnet_b2(weights=None)
        self.backbone.features[0][0] = nn.Conv2d(12, 32, kernel_size=3, stride=2, padding=1, bias=False)
        nn.init.kaiming_normal_(self.backbone.features[0][0].weight, mode='fan_out', nonlinearity='relu')
        self.avg_pool = nn.AdaptiveAvgPool2d(1)
        self.fc = nn.Linear(1408, 384)

    def forward(self, x):
        feat_map = None
        for idx, layer in enumerate(self.backbone.features):
            x = layer(x)
            if idx == 6:
                feat_map = x
        if feat_map is None:
            feat_map = x
        final_feat = self.avg_pool(x).view(x.size(0), -1)
        final_feat = self.fc(final_feat)
        return final_feat, feat_map

class BCAF(nn.Module):
    def __init__(self, C_s=384, C_t=208, dim=384, num_heads=8):
        super().__init__()
        self.dim = dim
        self.proj_s = nn.Conv1d(C_s, dim, 1)
        self.proj_t = nn.Conv1d(C_t, dim, 1)
        self.attn_st = nn.MultiheadAttention(dim, num_heads, batch_first=True)
        self.attn_ts = nn.MultiheadAttention(dim, num_heads, batch_first=True)
        self.norm = nn.LayerNorm(dim)

    def forward(self, feat_s_map, feat_t_map):
        B, C_s, T_s = feat_s_map.shape
        B, C_t, H, W = feat_t_map.shape

        feat_t_pooled = feat_t_map.mean(dim=2)
        feat_t_proj = self.proj_t(feat_t_pooled)
        feat_t_proj = feat_t_proj.permute(0, 2, 1)

        feat_s_pooled = F.adaptive_avg_pool1d(feat_s_map, output_size=W)
        feat_s_proj = self.proj_s(feat_s_pooled)
        feat_s_proj = feat_s_proj.permute(0, 2, 1)

        out_st, _ = self.attn_st(feat_s_proj, feat_t_proj, feat_t_proj)
        out_ts, _ = self.attn_ts(feat_t_proj, feat_s_proj, feat_s_proj)

        fused = feat_s_proj + out_st + feat_t_proj + out_ts
        fused = self.norm(fused)
        fused = fused.mean(dim=1)
        return fused

class ClassifierHead(nn.Module):
    def __init__(self, in_dim=384, hidden_dim=256, num_classes=5, dropout=0.2):
        super().__init__()
        self.fc1 = nn.Linear(in_dim, hidden_dim)
        self.fc2 = nn.Linear(hidden_dim, num_classes)
        self.relu = nn.ReLU(inplace=True)
        self.dropout = nn.Dropout(dropout)

    def forward(self, x):
        x = self.relu(self.fc1(x))
        x = self.dropout(x)
        return self.fc2(x)

class HRHead(nn.Module):
    def __init__(self, in_dim=384):
        super().__init__()
        self.fc = nn.Linear(in_dim, 1)

    def forward(self, x):
        return self.fc(x).squeeze(-1)

class RhythmHead(nn.Module):
    def __init__(self, in_dim=384, num_classes=5, dropout=0.2):
        super().__init__()
        self.fc1 = nn.Linear(in_dim, 128)
        self.fc2 = nn.Linear(128, num_classes)
        self.relu = nn.ReLU(inplace=True)
        self.dropout = nn.Dropout(dropout)

    def forward(self, x):
        x = self.relu(self.fc1(x))
        x = self.dropout(x)
        return self.fc2(x)

class DualModalModel(nn.Module):
    def __init__(self, dropout=0.2):
        super().__init__()
        self.branch_s = BranchS(dropout=dropout)
        self.branch_t = BranchT()
        self.bcaf = BCAF(C_s=384, C_t=208, dim=384, num_heads=8)
        self.cls_head = ClassifierHead(384, 256, 5, dropout=dropout)
        self.hr_head = HRHead(384)
        self.rhythm_head = RhythmHead(384, 5, dropout=dropout)

    def forward(self, sig, tf_img):
        feat_s, feat_s_map = self.branch_s(sig)
        feat_t, feat_t_map = self.branch_t(tf_img)
        fused = self.bcaf(feat_s_map, feat_t_map)
        logits = self.cls_head(fused)
        hr_pred = self.hr_head(fused)
        rhythm_logits = self.rhythm_head(fused)
        return logits, hr_pred, rhythm_logits

# ==================== 配置 ====================
SIGNAL_DIR = r"D:\paper\paper1\dataset\ptb-xl-a-large-publicly-available-electrocardiography-dataset-1.0.3\signals_npy"
TF_DIR = r"D:\Study\PythonProject\Test\ptbxl_tfimages"
MODEL_PATH = r"D:\Study\datastructure\output_ultimate\ensemble_models\model_seed_42.pth"  # 可改为 seed52, seed62

DEVICE = torch.device('cpu')
CLASS_NAMES = ['NORM', 'MI', 'STTC', 'CD', 'HYP']

# ==================== 工具函数 ====================
def list_samples(dir_path, ext='.npy', max_show=10):
    """列出目录中的前几个文件，帮助选择样本ID"""
    files = [f for f in os.listdir(dir_path) if f.endswith(ext)]
    if not files:
        print(f"目录 {dir_path} 中没有 {ext} 文件")
        return []
    print(f"找到 {len(files)} 个文件，示例:")
    for f in files[:max_show]:
        print(f"  {f}")
    return files

def load_sample(signal_path, tf_path):
    """加载信号和时频图，并做Z-score标准化"""
    sig = np.load(signal_path).astype(np.float32)  # (12, 5000)
    tf = np.load(tf_path).astype(np.float32)       # (12, 64, 250)

    # Z-score 标准化（与训练一致）
    sig = (sig - np.mean(sig, axis=1, keepdims=True)) / (np.std(sig, axis=1, keepdims=True) + 1e-6)
    tf = (tf - np.mean(tf, axis=(1,2), keepdims=True)) / (np.std(tf, axis=(1,2), keepdims=True) + 1e-6)

    # 转为 Tensor，增加 batch 维度
    sig_t = torch.from_numpy(sig).unsqueeze(0)  # (1, 12, 5000)
    tf_t = torch.from_numpy(tf).unsqueeze(0)    # (1, 12, 64, 250)
    return sig_t, tf_t

# ==================== 主程序 ====================
def main():
    print("="*60)
    print("ECG 诊断模型本地验证")
    print("="*60)

    # 1. 列出可用的样本，让用户选择
    print("\n[1] 检查数据集文件...")
    signal_files = list_samples(SIGNAL_DIR, ext='.npy')
    if not signal_files:
        print("错误：信号目录无文件，请检查路径。")
        return
    tf_files = list_samples(TF_DIR, ext='.npy')
    if not tf_files:
        print("错误：时频图目录无文件，请检查路径。")
        return

    # 取第一个文件的 ID（去掉扩展名）
    sample_id = os.path.splitext(signal_files[0])[0]
    print(f"\n将使用样本 ID: {sample_id}")

    signal_file = os.path.join(SIGNAL_DIR, f"{sample_id}.npy")
    tf_file = os.path.join(TF_DIR, f"{sample_id}.npy")
    if not os.path.exists(signal_file) or not os.path.exists(tf_file):
        print("错误：样本文件不存在，请检查路径或选择其他样本。")
        return

    # 2. 加载样本
    print("\n[2] 加载样本数据...")
    sig_t, tf_t = load_sample(signal_file, tf_file)

    # 3. 加载模型
    print(f"\n[3] 加载模型: {MODEL_PATH}")
    if not os.path.exists(MODEL_PATH):
        print("错误：模型文件不存在，请检查路径。")
        return

    model = DualModalModel(dropout=0.2)
    state_dict = torch.load(MODEL_PATH, map_location=DEVICE)
    # 严格加载，如果有缺失键会报错，方便发现不一致
    model.load_state_dict(state_dict, strict=True)
    model.to(DEVICE)
    model.eval()
    print("模型加载完成")

    # 4. 推理
    print("\n[4] 执行推理...")
    with torch.no_grad():
        logits, _, _ = model(sig_t.to(DEVICE), tf_t.to(DEVICE))
        probs = torch.softmax(logits, dim=1).cpu().numpy()[0]

    # 5. 输出结果
    print("\n" + "="*60)
    print("诊断概率分布：")
    for i, cls in enumerate(CLASS_NAMES):
        print(f"  {cls}: {probs[i]:.4f}")
    pred_idx = np.argmax(probs)
    print(f"\n预测诊断：{CLASS_NAMES[pred_idx]} (置信度 {probs[pred_idx]:.4f})")
    print("="*60)

if __name__ == "__main__":
    main()