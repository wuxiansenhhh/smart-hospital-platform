import os
import time
import numpy as np
import torch
from typing import Dict, Any
from fix_metadata import DualModalModel


class ECGPredictor:
    def __init__(self, config: dict):
        self.config = config
        self.device = torch.device('cpu')
        self.class_names = config.get('class_names', ['NORM', 'MI', 'STTC', 'CD', 'HYP'])
        self.tf_dir = config.get('tf_dir')

        weight_path = config['weight_path']
        self.model = DualModalModel(dropout=0.2)
        state_dict = torch.load(weight_path, map_location=self.device)
        self.model.load_state_dict(state_dict, strict=True)
        self.model.to(self.device)
        self.model.eval()
        print(f"  ✅ ECG 模型已加载: {weight_path}")

    def predict(self, file_path: str) -> Dict[str, Any]:
        start_time = time.time()

        sig, tf_img = self._load_sample(file_path)
        sig_t = torch.from_numpy(sig).unsqueeze(0).float().to(self.device)
        tf_t = torch.from_numpy(tf_img).unsqueeze(0).float().to(self.device)

        with torch.no_grad():
            logits, _, _ = self.model(sig_t, tf_t)
            probs = torch.softmax(logits, dim=1).cpu().numpy()[0]

        pred_idx = int(np.argmax(probs))
        result = {
            "predicted_class": self.class_names[pred_idx],
            "confidence": float(probs[pred_idx]),
            "probabilities": [float(p) for p in probs],
            "class_names": self.class_names,
            "processing_time_ms": (time.time() - start_time) * 1000
        }
        return result

    def _load_sample(self, signal_path: str):
        sig = np.load(signal_path).astype(np.float32)
        basename = os.path.basename(signal_path)
        tf_path = os.path.join(self.tf_dir, basename)
        if not os.path.exists(tf_path):
            raise FileNotFoundError(f"时频图不存在: {tf_path}")
        tf_img = np.load(tf_path).astype(np.float32)

        sig = (sig - np.mean(sig, axis=1, keepdims=True)) / (np.std(sig, axis=1, keepdims=True) + 1e-6)
        tf_img = (tf_img - np.mean(tf_img, axis=(1, 2), keepdims=True)) / (np.std(tf_img, axis=(1, 2), keepdims=True) + 1e-6)
        return sig, tf_img
