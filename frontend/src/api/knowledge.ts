import { api, getToken } from './client';

/** 知识文档 */
export interface KnowledgeDocument {
  id: string;
  filename: string;
  title: string;
  source: string;
  uploaded_at: string;
  chunk_count: number;
}

/** 检索结果 */
export interface SearchResult {
  text: string;
  title?: string;
  filename?: string;
  page?: number | null;
  heading?: string;
  score: number;
}

/** RAG 问答结果 */
export interface RagAnswer {
  query: string;
  answer: string;
  has_evidence: boolean;
  llm_used: boolean;
  mode: string;
  sources: {
    ref: string;
    title?: string;
    page?: number | null;
    heading?: string;
    score: number;
    text: string;
  }[];
}

/** 索引状态 */
export interface RagStatus {
  chunk_count: number;
  mode: string;
}

export const knowledgeApi = {
  status: () => api.get<RagStatus>('/knowledge/status'),
  documents: () => api.get<{ documents: KnowledgeDocument[] }>('/knowledge/documents'),
  search: (query: string, mode = 'hybrid', topK = 6) =>
    api.post<{ query: string; mode: string; results: SearchResult[] }>('/knowledge/search', {
      query,
      mode,
      top_k: topK,
    }),
  ask: (query: string, mode = 'hybrid', topK = 4) =>
    api.post<RagAnswer>('/knowledge/ask', { query, mode, top_k: topK }),
  remove: (docId: string) =>
    fetch(`/api/knowledge/documents/${docId}`, {
      method: 'DELETE',
      headers: { 'X-Auth-Token': getToken() || '' },
    }).then((r) => {
      if (!r.ok) throw new Error('删除失败');
      return r.json();
    }),
};

/** 上传文档（multipart，单独走 fetch 以支持文件流） */
export async function uploadKnowledgeDocument(
  file: File,
  title: string,
  source: string,
): Promise<{ doc_id: string; filename: string; chunks: number; status: string }> {
  const form = new FormData();
  form.append('file', file);
  form.append('title', title);
  form.append('source', source);

  const resp = await fetch('/api/knowledge/documents/upload', {
    method: 'POST',
    headers: {
      'X-Auth-Token': localStorage.getItem('hospital_token') || '',
    },
    body: form,
  });
  if (!resp.ok) {
    const err = await resp.json().catch(() => ({ message: '上传失败' }));
    throw new Error(err.message || `上传失败 ${resp.status}`);
  }
  return resp.json();
}
