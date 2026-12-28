"""
混合检索器：BM25 关键词检索 + 语义向量检索 + RRF 融合
"""
import math
import re
from typing import List, Dict, Any
import numpy as np

from .embedder import embed_query
from .store import get_all_chunks


# ---------- 中文分词（简单 2-gram，免依赖 jieba） ----------

def tokenize(text: str) -> List[str]:
    """简单中文分词：英文按单词，中文按字符 2-gram"""
    text = text.lower().strip()
    tokens = []
    # 英文单词
    for w in re.findall(r'[a-z0-9]+', text):
        tokens.append(w)
    # 中文 2-gram
    chinese = re.sub(r'[^\u4e00-\u9fa5]', '', text)
    for i in range(len(chinese) - 1):
        tokens.append(chinese[i:i+2])
    if len(chinese) == 1:
        tokens.append(chinese)
    return tokens


# ---------- BM25 ----------

class BM25Index:
    def __init__(self, chunks: List[Dict[str, Any]]):
        self.chunks = chunks
        self.docs_tokens = [tokenize(c["text"]) for c in chunks]
        self.doc_lens = [len(t) for t in self.docs_tokens]
        self.avgdl = sum(self.doc_lens) / max(len(self.doc_lens), 1)
        # 文档频率
        self.df: Dict[str, int] = {}
        for tokens in self.docs_tokens:
            for t in set(tokens):
                self.df[t] = self.df.get(t, 0) + 1
        self.N = len(chunks)
        self.k1 = 1.5
        self.b = 0.75

    def score(self, query: str) -> List[tuple]:
        q_tokens = tokenize(query)
        scores = [0.0] * self.N
        for qi in q_tokens:
            if qi not in self.df:
                continue
            idf = math.log(1 + (self.N - self.df[qi] + 0.5) / (self.df[qi] + 0.5))
            for i, tokens in enumerate(self.docs_tokens):
                tf = tokens.count(qi)
                if tf == 0:
                    continue
                denom = tf + self.k1 * (1 - self.b + self.b * self.doc_lens[i] / max(self.avgdl, 1))
                scores[i] += idf * (tf * (self.k1 + 1)) / denom
        ranked = sorted(enumerate(scores), key=lambda x: -x[1])
        return [(i, s) for i, s in ranked if s > 0]


# 全局索引缓存
_bm25_index = None
_chunks_cache = None
_chunks_signature = ""


def _rebuild_index():
    global _bm25_index, _chunks_cache, _chunks_signature
    chunks = get_all_chunks()
    # 用 chunk 数量 + 最新时间做简单签名，变化时重建
    sig = str(len(chunks)) + ":" + (chunks[0]["id"] if chunks else "")
    if sig != _chunks_signature or _bm25_index is None:
        _chunks_cache = chunks
        _bm25_index = BM25Index(chunks)
        _chunks_signature = sig
    return _chunks_cache, _bm25_index


def retrieve_bm25(query: str, top_k: int = 10) -> List[Dict[str, Any]]:
    chunks, index = _rebuild_index()
    results = index.score(query)[:top_k]
    return [{**chunks[i], "bm25_score": s, "vector_score": 0.0, "final_score": 0.0}
            for i, s in results]


def retrieve_semantic(query: str, top_k: int = 10) -> List[Dict[str, Any]]:
    chunks, _ = _rebuild_index()
    if not chunks:
        return []
    q_vec = embed_query(query)
    matrix = np.array([c["embedding"] for c in chunks])
    # cosine 相似度（向量已归一化）
    sims = matrix @ q_vec
    top_idx = np.argsort(-sims)[:top_k]
    return [{**chunks[i], "vector_score": float(sims[i]), "bm25_score": 0.0, "final_score": 0.0}
            for i in top_idx]


def _rrf_fuse(rank_lists: List[List[Dict]], k: int = 60) -> List[Dict]:
    """Reciprocal Rank Fusion"""
    scores: Dict[str, float] = {}
    items: Dict[str, Dict] = {}
    for ranked in rank_lists:
        for rank, item in enumerate(ranked):
            key = item["id"]
            rrf = 1.0 / (k + rank + 1)
            scores[key] = scores.get(key, 0.0) + rrf
            if key not in items:
                items[key] = item
    fused = []
    for key, s in sorted(scores.items(), key=lambda x: -x[1]):
        item = items[key]
        item["final_score"] = s
        fused.append(item)
    return fused


def retrieve_hybrid(query: str, top_k: int = 6) -> List[Dict[str, Any]]:
    """混合检索：BM25 + 语义 + RRF 融合"""
    bm25_results = retrieve_bm25(query, top_k=10)
    semantic_results = retrieve_semantic(query, top_k=10)
    if not bm25_results and not semantic_results:
        return []
    fused = _rrf_fuse([bm25_results, semantic_results])
    return fused[:top_k]


def index_status() -> Dict[str, Any]:
    chunks, _ = _rebuild_index()
    return {"chunk_count": len(chunks), "mode": "hybrid(bm25+semantic+rrf)"}
