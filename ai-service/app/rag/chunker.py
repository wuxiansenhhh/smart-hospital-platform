"""
文本分块器：固定长度 + 语义边界（标题/段落）
目标：每个 chunk 约 300-500 字，保留上下文。
"""
from typing import List, Dict, Any
import re


def split_text_smart(text: str, max_chunk_size: int = 400, overlap: int = 50) -> List[str]:
    """
    智能分块：优先按段落/句子切分，超长则按字符硬切。
    """
    # 先按双换行分段
    paragraphs = [p.strip() for p in re.split(r'\n\s*\n', text) if p.strip()]

    chunks = []
    current_chunk = ""

    for para in paragraphs:
        # 如果段落本身就超过 max_chunk_size，按句子切
        if len(para) > max_chunk_size:
            sentences = re.split(r'[。！？；.!?;]', para)
            for sent in sentences:
                sent = sent.strip()
                if not sent:
                    continue
                if len(current_chunk) + len(sent) > max_chunk_size and current_chunk:
                    chunks.append(current_chunk)
                    # 保留重叠
                    overlap_text = current_chunk[-overlap:] if overlap > 0 else ""
                    current_chunk = overlap_text + sent
                else:
                    current_chunk += sent + "。"
        else:
            # 正常段落
            if len(current_chunk) + len(para) > max_chunk_size and current_chunk:
                chunks.append(current_chunk)
                current_chunk = para
            else:
                if current_chunk:
                    current_chunk += "\n" + para
                else:
                    current_chunk = para

    if current_chunk:
        chunks.append(current_chunk)

    return [c.strip() for c in chunks if c.strip()]


def chunk_document(parsed_blocks: List[Dict[str, Any]],
                   max_chunk_size: int = 400) -> List[Dict[str, Any]]:
    """
    将解析后的文档块进一步分块。
    每个输出 chunk 保留来源元数据（文件名、页码、标题）。
    """
    chunks = []

    for block in parsed_blocks:
        text = block["text"]
        page = block.get("page")
        heading = block.get("heading", "")

        sub_chunks = split_text_smart(text, max_chunk_size=max_chunk_size)

        for idx, sub_text in enumerate(sub_chunks):
            chunks.append({
                "text": sub_text,
                "page": page,
                "heading": heading,
                "chunk_index": idx,
            })

    return chunks
