"""
RAG 知识库服务（独立 FastAPI 应用，端口 8002）
功能：文档上传/解析/分块/向量化、混合检索、RAG 问答
"""
import os
import uuid
import shutil
import time
from typing import Optional

from fastapi import FastAPI, UploadFile, File, Form, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel

from app.rag.parser import parse_document
from app.rag.chunker import chunk_document
from app.rag.embedder import embed_texts
from app.rag.store import upsert_document, delete_document, list_documents, find_duplicate
from app.rag.retriever import retrieve_hybrid, retrieve_bm25, retrieve_semantic, index_status
from app.rag.generator import generate_answer

app = FastAPI(title="RAG 知识库服务", version="1.0.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# 上传文件暂存目录
UPLOAD_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "data", "uploads")
os.makedirs(UPLOAD_DIR, exist_ok=True)


class AskRequest(BaseModel):
    query: str
    top_k: int = 4
    mode: str = "hybrid"  # hybrid | bm25 | semantic


class SearchRequest(BaseModel):
    query: str
    top_k: int = 6
    mode: str = "hybrid"


@app.get("/api/rag/health")
def health():
    return {"status": "healthy", "service": "rag-knowledge-base"}


@app.get("/api/rag/status")
def status():
    """索引状态"""
    return index_status()


@app.get("/api/rag/documents")
def get_documents():
    """文档列表"""
    return {"documents": list_documents()}


@app.post("/api/rag/documents/upload")
async def upload_document(
    file: UploadFile = File(...),
    title: str = Form(""),
    source: str = Form(""),
):
    """
    上传文档：保存 → 解析 → 分块 → 向量化 → 入库
    """
    filename = file.filename
    ext = os.path.splitext(filename)[1].lower()
    if ext not in (".pdf", ".docx", ".doc", ".md", ".markdown", ".txt"):
        raise HTTPException(400, f"不支持的文件类型: {ext}")

    # 重复检测
    existing = find_duplicate(filename)
    doc_id = existing["id"] if existing else f"doc-{uuid.uuid4().hex[:12]}"

    # 保存文件
    save_path = os.path.join(UPLOAD_DIR, f"{doc_id}{ext}")
    with open(save_path, "wb") as f:
        shutil.copyfileobj(file.file, f)

    try:
        # 解析
        parsed = parse_document(save_path)
        if not parsed:
            raise HTTPException(400, "文档解析结果为空")

        # 分块
        chunks = chunk_document(parsed, max_chunk_size=400)
        if not chunks:
            raise HTTPException(400, "分块结果为空")

        # 向量化
        texts = [c["text"] for c in chunks]
        embeddings = embed_texts(texts)

        # 入库
        doc = {
            "id": doc_id,
            "filename": filename,
            "title": title or filename,
            "source": source or filename,
        }
        chunk_records = []
        for i, (c, emb) in enumerate(zip(chunks, embeddings)):
            chunk_records.append({
                "id": f"{doc_id}-c{i}",
                "text": c["text"],
                "page": c.get("page"),
                "heading": c.get("heading", ""),
                "chunk_index": c.get("chunk_index", i),
                "embedding": emb,
            })

        upsert_document(doc, chunk_records)

        return {
            "doc_id": doc_id,
            "filename": filename,
            "title": doc["title"],
            "chunks": len(chunks),
            "pages": len(parsed),
            "duplicate_replaced": bool(existing),
            "status": "indexed",
        }
    except HTTPException:
        raise
    except Exception as e:
        raise HTTPException(500, f"文档处理失败: {str(e)}")


@app.delete("/api/rag/documents/{doc_id}")
def remove_document(doc_id: str):
    """删除文档及其 chunks"""
    ok = delete_document(doc_id)
    if not ok:
        raise HTTPException(404, "文档不存在")
    return {"doc_id": doc_id, "deleted": True}


@app.post("/api/rag/search")
def search(req: SearchRequest):
    """混合检索（不生成答案）"""
    if req.mode == "bm25":
        results = retrieve_bm25(req.query, top_k=req.top_k)
    elif req.mode == "semantic":
        results = retrieve_semantic(req.query, top_k=req.top_k)
    else:
        results = retrieve_hybrid(req.query, top_k=req.top_k)

    return {
        "query": req.query,
        "mode": req.mode,
        "results": [
            {
                "text": r["text"],
                "title": r.get("title"),
                "filename": r.get("filename"),
                "page": r.get("page"),
                "heading": r.get("heading"),
                "score": round(float(r.get("final_score") or r.get("bm25_score") or r.get("vector_score")), 4),
            }
            for r in results
        ],
    }


@app.post("/api/rag/ask")
def ask(req: AskRequest):
    """RAG 端到端问答"""
    return generate_answer(req.query, top_k=req.top_k, mode=req.mode)


@app.get("/api/health")
def health2():
    return {"status": "healthy", "service": "rag-service"}


# ==================== Text-to-SQL 自然语言数据分析 ====================

from app.text2sql.engine import (
    validate_sql, extract_schema, build_schema_prompt,
    generate_sql_with_llm, execute_query, SqlValidationError, ALLOWED_TABLES,
)


class NlQueryRequest(BaseModel):
    question: str
    auto_fix: bool = True  # SQL 执行失败时是否自动修复一次


@app.get("/api/analytics/schema")
def get_schema():
    """返回可查询的表结构白名单（脱敏，不含敏感字段）"""
    return {
        "allowed_tables": ALLOWED_TABLES,
        "note": "Text-to-SQL 可访问的业务表白名单",
    }


@app.post("/api/analytics/query")
def nl_query(req: NlQueryRequest):
    """
    自然语言 → SQL → 安全校验 → 只读执行 → 表格数据
    """
    # 数据库连接（从环境变量读取，不硬编码；占位符仅提示需配置）
    db_url = os.getenv("RAG_PG_URL", "postgresql://hospital_ro:CHANGE_ME@localhost:5432/hospital_eval")
    db_user = os.getenv("RAG_PG_USER", "hospital_ro")
    db_password = os.getenv("RAG_PG_PASSWORD", "")

    # 1. 提取 schema（首次会连接数据库，失败时用静态白名单兜底）
    schema = extract_schema(db_url, db_user, db_password)
    schema_prompt = build_schema_prompt(schema)

    # 2. LLM 生成 SQL
    try:
        sql = generate_sql_with_llm(req.question, schema_prompt)
    except RuntimeError as e:
        raise HTTPException(503, f"SQL 生成失败（未配置 LLM Key）: {str(e)}")
    except Exception as e:
        raise HTTPException(500, f"LLM 调用失败: {str(e)}")

    # 3. 安全校验
    try:
        safe_sql = validate_sql(sql)
    except SqlValidationError as e:
        raise HTTPException(400, f"SQL 安全校验未通过: {str(e)}")

    # 4. 执行
    result = execute_query(safe_sql, db_url, db_user, db_password)

    # 5. 执行失败时自动修复一次
    if result.get("error") and req.auto_fix:
        try:
            fix_prompt = f"原问题：{req.question}\n生成的 SQL：{sql}\n执行报错：{result['error']}\n请修正 SQL，只返回修正后的语句"
            fixed_sql = generate_sql_with_llm(fix_prompt, schema_prompt)
            safe_fixed = validate_sql(fixed_sql)
            result = execute_query(safe_fixed, db_url, db_user, db_password)
            result["auto_fixed"] = True
            result["original_sql"] = sql
            result["fixed_sql"] = safe_fixed
        except Exception as fix_err:
            result["fix_error"] = str(fix_err)

    return {
        "question": req.question,
        "sql": safe_sql,
        "columns": result.get("columns", []),
        "rows": result.get("rows", []),
        "row_count": result.get("row_count", 0),
        "elapsed_ms": result.get("elapsed_ms"),
        "error": result.get("error"),
        "auto_fixed": result.get("auto_fixed", False),
    }


if __name__ == "__main__":
    import uvicorn
    uvicorn.run(app, host="0.0.0.0", port=8002)
