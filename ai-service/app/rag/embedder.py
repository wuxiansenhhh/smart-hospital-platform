"""
Embedding 模型：使用 BAAI/bge-small-zh-v1.5
CPU 推理，维度 512。
"""
import os
from typing import List, Optional
import numpy as np

# 全局模型单例
_model = None
_model_name = None


def get_model(model_name: str = "BAAI/bge-small-zh-v1.5"):
    """懒加载模型（单例）"""
    global _model, _model_name

    if _model is not None and _model_name == model_name:
        return _model

    try:
        from sentence_transformers import SentenceTransformer
        print(f"[RAG] 正在加载 Embedding 模型: {model_name} ...")
        _model = SentenceTransformer(model_name, device="cpu")
        _model_name = model_name
        print(f"[RAG] 模型加载完成，维度: {_model.get_sentence_embedding_dimension()}")
        return _model
    except Exception as e:
        print(f"[RAG] 模型加载失败: {e}")
        raise


def embed_texts(texts: List[str]) -> np.ndarray:
    """
    将文本列表转为向量矩阵 (n, dim)
    """
    model = get_model()
    embeddings = model.encode(texts, normalize_embeddings=True, show_progress_bar=False)
    return np.array(embeddings, dtype=np.float32)


def embed_query(text: str) -> np.ndarray:
    """
    单条查询向量化
    """
    return embed_texts([text])[0]


def get_embedding_dim() -> int:
    """获取模型输出维度"""
    model = get_model()
    return model.get_sentence_embedding_dimension()
