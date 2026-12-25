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
import uuid

# 1) 将 langgraph 等依赖（安装在项目内 site-packages311）加入 import 路径
_HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(_HERE, 'site-packages311'))
# 2) 将 ai-service 根目录加入路径，便于 import app.medical_record / app.rehab_plan
sys.path.insert(0, _HERE)

from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel
from typing import Optional, Dict, Any, List

from app.agents.supervisor import supervisor
from app.agents.followup_graph import FollowupWorkflow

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


class FollowupStartRequest(BaseModel):
    patient: Dict[str, Any]
    thread_id: Optional[str] = None
    feedback: Optional[str] = ""


class FollowupFeedbackRequest(BaseModel):
    feedback: str


followup_workflow = FollowupWorkflow()


@app.post("/api/agents/followup/start")
async def followup_start(request: FollowupStartRequest):
    """启动随访：风险分层 → 康复计划 → 问卷 → 任务/人工升级。"""
    if not request.patient:
        raise HTTPException(status_code=400, detail="patient 不能为空")
    thread_id = request.thread_id or f"fu-{uuid.uuid4().hex[:12]}"
    result = await followup_workflow.astart(request.patient, thread_id)
    if request.feedback:
        result = await followup_workflow.afeedback(thread_id, request.feedback)
    return result


@app.post("/api/agents/followup/{thread_id}/feedback")
async def followup_feedback(thread_id: str, request: FollowupFeedbackRequest):
    """在既有随访会话上提交患者反馈；异常反馈触发人工升级。"""
    if not request.feedback.strip():
        raise HTTPException(status_code=400, detail="feedback 不能为空")
    try:
        return await followup_workflow.afeedback(thread_id, request.feedback)
    except Exception as e:
        raise HTTPException(status_code=500, detail=str(e))


@app.get("/api/agents/followup/{thread_id}")
async def followup_state(thread_id: str):
    """查询随访会话的完整状态（风险、问卷、任务、审计轨迹）。"""
    return followup_workflow.get_state(thread_id)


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
            "LangGraph随访工作流",
        ]
    }


@app.get("/api/health")
async def health():
    return {"status": "healthy", "service": "clinical-agent-supervisor"}
