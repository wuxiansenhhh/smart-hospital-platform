"""
文档解析器：支持 PDF / Word / Markdown / TXT
统一返回纯文本，保留页码/段落信息用于引用。
"""
import os
from typing import List, Dict, Any


def parse_pdf(file_path: str) -> List[Dict[str, Any]]:
    """解析 PDF，按页返回文本块"""
    try:
        from pypdf import PdfReader
    except ImportError:
        raise RuntimeError("pypdf 未安装")

    reader = PdfReader(file_path)
    pages = []
    for i, page in enumerate(reader.pages):
        text = page.extract_text() or ""
        text = text.strip()
        if text:
            pages.append({
                "page": i + 1,
                "text": text,
            })
    return pages


def parse_docx(file_path: str) -> List[Dict[str, Any]]:
    """解析 Word 文档，按段落返回"""
    try:
        from docx import Document
    except ImportError:
        raise RuntimeError("python-docx 未安装")

    doc = Document(file_path)
    paragraphs = []
    for i, para in enumerate(doc.paragraphs):
        text = para.text.strip()
        if text:
            paragraphs.append({
                "page": None,
                "paragraph": i + 1,
                "text": text,
            })
    return paragraphs


def parse_markdown(file_path: str) -> List[Dict[str, Any]]:
    """解析 Markdown，按标题分块"""
    with open(file_path, "r", encoding="utf-8") as f:
        content = f.read()

    # 简单按标题分块
    blocks = []
    current_heading = "前言"
    current_text = []

    for line in content.split("\n"):
        if line.startswith("#"):
            if current_text:
                blocks.append({
                    "page": None,
                    "heading": current_heading,
                    "text": "\n".join(current_text).strip(),
                })
            current_heading = line.lstrip("#").strip()
            current_text = []
        else:
            current_text.append(line)

    if current_text:
        blocks.append({
            "page": None,
            "heading": current_heading,
            "text": "\n".join(current_text).strip(),
        })

    return [b for b in blocks if b["text"]]


def parse_txt(file_path: str) -> List[Dict[str, Any]]:
    """解析纯文本，按行返回"""
    with open(file_path, "r", encoding="utf-8") as f:
        lines = f.readlines()

    blocks = []
    for i, line in enumerate(lines):
        text = line.strip()
        if text:
            blocks.append({
                "page": None,
                "line": i + 1,
                "text": text,
            })
    return blocks


def parse_document(file_path: str) -> List[Dict[str, Any]]:
    """
    根据文件扩展名自动选择解析器。
    返回: [{"page": int|None, "text": str, "metadata": {...}}, ...]
    """
    ext = os.path.splitext(file_path)[1].lower()

    if ext == ".pdf":
        return parse_pdf(file_path)
    elif ext in (".docx", ".doc"):
        return parse_docx(file_path)
    elif ext in (".md", ".markdown"):
        return parse_markdown(file_path)
    elif ext == ".txt":
        return parse_txt(file_path)
    else:
        raise ValueError(f"不支持的文件类型: {ext}")
