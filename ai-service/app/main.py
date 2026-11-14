import os
import sys
from typing import List, Optional
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel
from app.models import PredictRequest, PredictResponse
from app.registry import ModelRegistry

sys.path.append(os.path.dirname(os.path.abspath(__file__)))

app = FastAPI(title="AI 模型服务", version="1.1.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

CONFIG_PATH = os.path.join(os.path.dirname(os.path.dirname(__file__)), "config.yaml")
registry = ModelRegistry(CONFIG_PATH)


# ============================================================
# 时间序列预测端点（ARIMA + ETS Ensemble，无状态，不走 registry）
# ============================================================

class ForecastRequest(BaseModel):
    dates: List[str]
    values: List[float]
    days: Optional[int] = 7


@app.post("/api/forecast/outpatient")
async def forecast_outpatient(request: ForecastRequest):
    """门诊量预测（未来 7 天，基于历史挂号数据）"""
    return _do_forecast(request, label="outpatient", default_days=7)


@app.post("/api/forecast/bed")
async def forecast_bed(request: ForecastRequest):
    """床位占用预测（未来 3 天）"""
    return _do_forecast(request, label="bed", default_days=3)


@app.post("/api/forecast/drug")
async def forecast_drug(request: ForecastRequest):
    """药品需求预测（未来 7 天）"""
    return _do_forecast(request, label="drug", default_days=7)


def _do_forecast(request: ForecastRequest, label: str, default_days: int):
    from app.forecast import forecast_from_dates_values

    days = request.days or default_days
    if len(request.dates) != len(request.values):
        raise HTTPException(status_code=400, detail="dates 和 values 长度必须一致")
    if len(request.dates) < 7:
        raise HTTPException(status_code=400, detail=f"历史数据至少需要 7 天（当前 {len(request.dates)} 天）")

    try:
        result = forecast_from_dates_values(request.dates, request.values, days)
        return {
            "status": "success",
            "target": label,
            "history_days": len(request.dates),
            "forecast_days": days,
            "forecast_dates": result.get('forecast_dates', []),
            "predictions": result['predictions'],
            "lower_bound": result['lower_bound'],
            "upper_bound": result['upper_bound'],
            "ensemble": result.get('ensemble'),
            "arima_used": result.get('arima_used'),
            "ets_used": result.get('ets_used'),
            "note": result.get('note'),
        }
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"预测失败: {e}")


# ============================================================
# 原有模型推理端点
# ============================================================

@app.get("/api/models")
async def list_models():
    return {"status": "success", "models": registry.list_models()}


@app.post("/api/models/{model_id}/predict")
async def predict(model_id: str, request: PredictRequest):
    predictor = registry.get_predictor(model_id)
    if not predictor:
        raise HTTPException(status_code=404, detail=f"模型 '{model_id}' 不存在")

    try:
        result = predictor.predict(request.file_path)
        info = registry.get_model_info(model_id)
        return PredictResponse(
            model_id=model_id,
            model_name=info.name if info else model_id,
            prediction=result,
            probabilities=result.get('probabilities'),
            class_names=result.get('class_names'),
            confidence=result.get('confidence'),
            processing_time_ms=result.get('processing_time_ms', 0)
        )
    except FileNotFoundError as e:
        raise HTTPException(status_code=404, detail=str(e))
    except Exception as e:
        raise HTTPException(status_code=500, detail=str(e))


# ============================================================
# AI 病历生成端点（规则引擎 / DeepSeek LLM 双模式）
# ============================================================

class MedicalRecordRequest(BaseModel):
    patientName: Optional[str] = ''
    age: Optional[str] = ''
    gender: Optional[str] = ''
    chiefComplaint: str
    presentIllness: Optional[str] = ''
    physicalExam: Optional[str] = ''


@app.post("/api/ai/medical-record/generate")
async def generate_medical_record(request: MedicalRecordRequest):
    """AI 生成门诊病历草稿（结构化 JSON，可直接填入病历表单）"""
    from app.medical_record import generate_medical_record as _gen

    if not request.chiefComplaint or len(request.chiefComplaint.strip()) < 2:
        raise HTTPException(status_code=400, detail="主诉至少需要 2 个字符")

    result = _gen(
        patient_name=request.patientName,
        age=request.age,
        gender=request.gender,
        chief_complaint=request.chiefComplaint,
        present_illness=request.presentIllness,
        physical_exam=request.physicalExam,
    )

    return {
        "status": "success",
        "mode": result.get('mode'),
        "result": {
            "diagnosis": result.get('diagnosis'),
            "treatmentPlan": result.get('treatment_plan'),
            "examSuggestions": result.get('exam_suggestions'),
            "healthAdvice": result.get('health_advice'),
            "referral": result.get('referral'),
        },
        "matched_keywords": result.get('matched_keywords', []),
        "urgent": result.get('urgent', False),
        "processingTimeMs": result.get('processing_time_ms', 0),
        "disclaimer": "AI 建议仅供参考，需医生结合临床综合判断。",
    }


# ============================================================
# AI 康复计划 + 随访辅助端点
# ============================================================

class RehabPlanRequest(BaseModel):
    patientName: Optional[str] = ''
    age: Optional[str] = ''
    gender: Optional[str] = ''
    dischargeDiagnosis: str
    dischargeInstructions: Optional[str] = ''
    surgeryInfo: Optional[str] = ''


@app.post("/api/ai/rehab-plan/generate")
async def generate_rehab_plan(request: RehabPlanRequest):
    """AI 生成个性化康复计划（规则引擎，覆盖 8 种常见诊断）"""
    from app.rehab_plan import generate_rehab_plan as _gen

    if not request.dischargeDiagnosis:
        raise HTTPException(status_code=400, detail="出院诊断不能为空")

    result = _gen(
        patient_name=request.patientName,
        age=request.age,
        gender=request.gender,
        discharge_diagnosis=request.dischargeDiagnosis,
        discharge_instructions=request.dischargeInstructions,
        surgery_info=request.surgeryInfo,
    )

    return {
        "status": "success",
        "mode": result.get('mode'),
        "result": {
            "medicationPlan": result.get('medication_plan'),
            "revisitDate": result.get('revisit_date'),
            "revisitDept": result.get('revisit_dept'),
            "dietAdvice": result.get('diet_advice'),
            "exerciseAdvice": result.get('exercise_advice'),
            "precautions": result.get('precautions'),
        },
        "matched_keywords": result.get('matched_keywords', []),
        "processingTimeMs": result.get('processing_time_ms', 0),
        "disclaimer": "AI 康复计划仅供参考，需医生审核后执行。",
    }


class AbnormalCheckRequest(BaseModel):
    response: str


@app.post("/api/ai/followup/abnormal-check")
async def check_abnormal(request: AbnormalCheckRequest):
    """检测随访反馈是否包含异常关键词"""
    from app.rehab_plan import detect_abnormal_response
    return detect_abnormal_response(request.response)


class FollowupMessageRequest(BaseModel):
    daysAfterDischarge: int
    revisitDept: Optional[str] = ''
    revisitDate: Optional[str] = ''


@app.post("/api/ai/followup/build-message")
async def build_followup_message(request: FollowupMessageRequest):
    """根据随访节点构建随访消息"""
    from app.rehab_plan import build_followup_message
    return build_followup_message(
        request.daysAfterDischarge,
        request.revisitDept or '',
        request.revisitDate or '',
    )


@app.get("/api/health")
async def health():
    return {"status": "healthy", "models_loaded": len(registry.models), "forecast_enabled": True}
