"""
临床辅助决策多智能体服务（LangGraph Supervisor）
独立运行于 Python 3.11 + 端口 8001。

说明：
  - LangGraph 需要 Python 3.9+，而原有 ai-service（8000）运行在 Python 3.6
    （依赖 torch/statsmodels/torchvision 等），二者无法共存于同一进程。
  - 本服务复用 ai-service 中纯 Python 的 medical_record.py / rehab_plan.py
    （规则引擎），ECG 诊断 Agent 通过 HTTP 转发到 8000 的既有 ECG 双分支模型。
"""
import os
import sys

# 1) 将 langgraph 等依赖（安装在项目内 site-packages311）加入 import 路径
_HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(_HERE, 'site-packages311'))
# 2) 将 ai-service 根目录加入路径，便于 import app.medical_record / app.rehab_plan
sys.path.insert(0, _HERE)

from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel
from typing import Optional, Dict, Any

from app.agents.supervisor import supervisor

app = FastAPI(title="临床辅助决策多智能体服务", version="1.0.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


class AgentChatRequest(BaseModel):
    input: str
    thread_id: Optional[str] = "default"


@app.post("/api/agent/chat")
async def agent_chat(request: AgentChatRequest):
    """多智能体对话接口"""
    user_input = request.input
    thread_id = request.thread_id or "default"

    if not user_input:
        raise HTTPException(status_code=400, detail="input 不能为空")

    try:
        result = await supervisor.process(user_input, thread_id)
        return result
    except Exception as e:
        raise HTTPException(status_code=500, detail=str(e))


@app.get("/api/agent/health")
async def agent_health():
    """智能体服务健康检查"""
    return {
        "status": "healthy",
        "agents": [
            "Supervisor",
            "ECG诊断Agent",
            "病历生成Agent",
            "随访管理Agent",
            "ChatAgent",
        ]
    }


@app.get("/api/health")
async def health():
    return {"status": "healthy", "service": "clinical-agent-supervisor"}
