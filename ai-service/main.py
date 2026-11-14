"""
智慧医院 AI 服务（Phase 1 Mock 桩）
--------------------------------
提供三个 Mock 接口，接口契约与未来真实模型保持一致，便于平滑替换：
  POST /ai/diagnosis      智能诊断辅助（TOP3 可能诊断）
  POST /ai/emr-qc         病历质控（完整性/术语/逻辑）
  POST /ai/risk-warning   风险预警（VTE/术后/脓毒症）

启动：uvicorn main:app --reload --port 8000
文档：http://localhost:8000/docs
"""

from datetime import datetime
from typing import List, Literal, Optional

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel

app = FastAPI(
    title="智慧医院 AI 服务",
    version="1.0.0",
    description="Phase 1 Mock 桩：诊断 / 质控 / 风险预警。后续接入 DeepSeek 与 ECG 模型。",
)

# 开发期允许前端直连（Vite 代理已规避跨域，此处保留以备直接调用）
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)


# ============ 请求 / 响应模型 ============

class DiagnosisRequest(BaseModel):
    patientId: Optional[int] = None
    chiefComplaint: str
    vitals: Optional[dict] = None
    examFindings: Optional[str] = None


class DiagnosisItem(BaseModel):
    diagnosis: str
    icd10: str
    probability: float
    evidence: List[str]


class DiagnosisResponse(BaseModel):
    requestId: str
    top3: List[DiagnosisItem]
    disclaimer: str


class EmrQcRequest(BaseModel):
    emrText: str
    recordType: Optional[str] = None


class EmrIssue(BaseModel):
    type: Literal["COMPLETENESS", "TERMINOLOGY", "LOGIC"]
    severity: Literal["LOW", "MEDIUM", "HIGH"]
    field: str
    message: str
    suggestion: Optional[str] = None


class EmrQcResponse(BaseModel):
    requestId: str
    issues: List[EmrIssue]
    score: int


class RiskWarningRequest(BaseModel):
    patientId: int
    context: Optional[dict] = None


class RiskWarningResponse(BaseModel):
    requestId: str
    riskLevel: Literal["LOW", "MEDIUM", "HIGH"]
    score: int
    recommendations: List[str]


class GuideRequest(BaseModel):
    """智能导诊请求"""
    symptom: str
    age: Optional[int] = None
    gender: Optional[int] = None


class GuideItem(BaseModel):
    deptName: str
    score: float
    reason: str


class GuideResponse(BaseModel):
    requestId: str
    top3: List[GuideItem]
    disclaimer: str


class EcgRequest(BaseModel):
    """ECG 判读请求（Phase 3 传入采集描述，Phase 4 传原始波形）"""
    patientId: Optional[int] = None
    leadCount: int = 12
    heartRate: Optional[int] = None
    waveformHint: Optional[str] = None


class EcgResponse(BaseModel):
    requestId: str
    rhythm: str
    heartRate: int
    diagnosis: str
    confidence: float
    findings: List[str]
    disclaimer: str


class MedicationReviewItem(BaseModel):
    severity: Literal["HIGH", "MEDIUM", "LOW"]
    field: str
    message: str
    suggestion: Optional[str] = None


class MedicationReviewRequest(BaseModel):
    """合理用药审核请求"""
    drugs: List[str]
    patientAge: Optional[int] = None
    allergies: Optional[List[str]] = None


class MedicationReviewResponse(BaseModel):
    requestId: str
    passed: bool
    issues: List[MedicationReviewItem]


# ============ 工具 ============

def _request_id(prefix: str, suffix: str = "") -> str:
    ts = datetime.now().strftime("%Y%m%d%H%M%S")
    return f"{prefix}-{ts}-{suffix}" if suffix else f"{prefix}-{ts}"


# ============ 接口 ============

@app.post("/ai/diagnosis", response_model=DiagnosisResponse, tags=["智能诊断"])
def diagnosis(req: DiagnosisRequest):
    """根据主诉与查体，返回 TOP3 可能诊断及依据（Mock）。"""
    cc = req.chiefComplaint or ""
    if any(k in cc for k in ["咽痛", "咳嗽", "鼻塞", "流涕", "打喷嚏"]):
        top3 = [
            DiagnosisItem(diagnosis="急性上呼吸道感染", icd10="J00.x", probability=0.62,
                          evidence=["主诉含上呼吸道症状", "病程较短"]),
            DiagnosisItem(diagnosis="急性咽炎", icd10="J02.9", probability=0.21,
                          evidence=["咽痛描述"]),
            DiagnosisItem(diagnosis="过敏性鼻炎", icd10="J30.9", probability=0.10,
                          evidence=["打喷嚏、流涕"]),
        ]
    elif any(k in cc for k in ["腹痛", "腹泻", "恶心", "呕吐"]):
        top3 = [
            DiagnosisItem(diagnosis="急性胃肠炎", icd10="K52.9", probability=0.55,
                          evidence=["腹痛腹泻", "可疑饮食不当"]),
            DiagnosisItem(diagnosis="急性阑尾炎", icd10="K35.9", probability=0.18,
                          evidence=["需排查转移性右下腹痛"]),
            DiagnosisItem(diagnosis="肠易激综合征", icd10="K58.9", probability=0.09,
                          evidence=["需结合既往史"]),
        ]
    else:
        top3 = [
            DiagnosisItem(diagnosis="需进一步检查鉴别", icd10="R69.x", probability=0.40,
                          evidence=["主诉信息不足"]),
            DiagnosisItem(diagnosis="焦虑状态", icd10="F41.1", probability=0.10,
                          evidence=["排除器质性疾病后考虑"]),
            DiagnosisItem(diagnosis="亚健康", icd10="Z73.3", probability=0.08,
                          evidence=["无明确阳性体征"]),
        ]
    return DiagnosisResponse(
        requestId=_request_id("DX", str(req.patientId) if req.patientId else "X"),
        top3=top3,
        disclaimer="本结果为 AI 辅助参考，不作为诊断依据，请结合临床判断。",
    )


@app.post("/ai/emr-qc", response_model=EmrQcResponse, tags=["病历质控"])
def emr_qc(req: EmrQcRequest):
    """基于规则的病历质控：术语规范性、文书完整性（Mock）。"""
    text = req.emrText or ""
    issues: List[EmrIssue] = []

    if "心梗" in text:
        issues.append(EmrIssue(
            type="TERMINOLOGY", severity="MEDIUM", field="诊断",
            message='使用了非规范术语"心梗"',
            suggestion='建议改为"急性心肌梗死"',
        ))
    if len(text) > 20 and "既往史" not in text:
        issues.append(EmrIssue(
            type="COMPLETENESS", severity="HIGH", field="既往史",
            message="病历缺少既往史",
            suggestion="请补充既往史",
        ))
    if len(text) > 20 and "查体" not in text:
        issues.append(EmrIssue(
            type="COMPLETENESS", severity="HIGH", field="查体",
            message="病历缺少查体记录",
            suggestion="请补充查体",
        ))
    if "手术" in text and "知情同意" not in text:
        issues.append(EmrIssue(
            type="COMPLETENESS", severity="HIGH", field="知情同意书",
            message="手术记录缺少知情同意",
            suggestion="请补充知情同意书签署信息",
        ))
    score = max(0, 100 - len(issues) * 15)
    return EmrQcResponse(
        requestId=_request_id("QC"),
        issues=issues,
        score=score,
    )


@app.post("/ai/risk-warning", response_model=RiskWarningResponse, tags=["风险预警"])
def risk_warning(req: RiskWarningRequest):
    """患者风险预警：VTE / 术后并发症等（Mock）。"""
    ctx = req.context or {}
    risk_type = ctx.get("type", "VTE")

    if risk_type == "VTE":
        return RiskWarningResponse(
            requestId=_request_id("RW", str(req.patientId)),
            riskLevel="HIGH", score=7,
            recommendations=[
                "建议启动机械性预防（弹力袜/间歇充气加压）",
                "评估药物预防（低分子肝素）禁忌",
                "每日复查 Caprini 评分",
            ],
        )
    if risk_type == "POSTOP":
        return RiskWarningResponse(
            requestId=_request_id("RW", str(req.patientId)),
            riskLevel="MEDIUM", score=5,
            recommendations=[
                "密切监测生命体征",
                "关注切口及引流情况",
                "预防性镇痛管理",
            ],
        )
    return RiskWarningResponse(
        requestId=_request_id("RW", str(req.patientId)),
        riskLevel="LOW", score=2,
        recommendations=["常规观察", "鼓励早期活动"],
    )


@app.post("/ai/guide", response_model=GuideResponse, tags=["智能导诊"])
def guide(req: GuideRequest):
    """根据症状推荐就诊科室（规则 Mock，Phase 4 接 LLM）。"""
    s = req.symptom or ""
    rules = [
        (["胸痛", "心悸", "胸闷", "心慌", "冠心病", "血压高", "高血压"], "内科", 0.9, "涉及心血管症状"),
        (["咳嗽", "咽痛", "发热", "感冒", "流涕", "气促"], "内科", 0.85, "呼吸系统症状"),
        (["腹痛", "腹泻", "恶心", "呕吐", "反酸", "烧心", "便秘"], "内科", 0.82, "消化系统症状"),
        (["骨折", "外伤", "疼痛", "包块", "肿物", "腰痛"], "外科", 0.8, "需外科评估"),
        (["怀孕", "妊娠", "月经", "白带", "备孕"], "妇产科", 0.92, "妇产科专科症状"),
        (["孩子", "儿童", "小儿", "婴儿"], "儿科", 0.9, "未成年患者"),
        (["视力", "看不清", "眼红", "眼痛", "流泪"], "眼科", 0.88, "眼部症状"),
        (["耳鸣", "听力", "鼻塞", "耳痛", "打鼾"], "耳鼻喉科", 0.86, "耳鼻喉症状"),
        (["皮疹", "瘙痒", "过敏", "湿疹", "痤疮"], "皮肤科", 0.9, "皮肤症状"),
    ]
    matched = [(dept, score, reason) for kws, dept, score, reason in rules
               if any(k in s for k in kws)]
    if not matched:
        matched = [("内科", 0.5, "症状不典型，建议首诊内科"),
                   ("急诊科", 0.3, "如症状紧急请直接前往急诊"),
                   ("外科", 0.2, "如伴外伤请前往外科")]
    matched.sort(key=lambda x: -x[1])
    top3 = [GuideItem(deptName=d, score=sc, reason=r) for d, sc, r in matched[:3]]
    return GuideResponse(
        requestId=_request_id("GD"),
        top3=top3,
        disclaimer="导诊建议仅供参考，不能替代医生诊断；急危重症请直接拨打120或前往急诊。",
    )


@app.post("/ai/ecg", response_model=EcgResponse, tags=["心电判读"])
def ecg(req: EcgRequest):
    """ECG 智能判读（Mock，Phase 4 接入自研 PyTorch ECG 模型）。"""
    hint = (req.waveformHint or "").lower()
    hr = req.heartRate or 75

    if "房颤" in hint or "af" in hint or (req.heartRate and req.heartRate > 110):
        return EcgResponse(
            requestId=_request_id("ECG", str(req.patientId or "X")),
            rhythm="心房颤动", heartRate=hr,
            diagnosis="心房颤动 (I48.x)",
            confidence=0.91,
            findings=["P波消失，代之以f波", "RR间期绝对不齐", "建议抗凝评估（CHA2DS2-VASc评分）"],
            disclaimer="AI 判读仅供心电图医师复核参考。",
        )
    if "st" in hint or "抬高" in hint:
        return EcgResponse(
            requestId=_request_id("ECG", str(req.patientId or "X")),
            rhythm="窦性心律", heartRate=hr,
            diagnosis="ST-T 改变，建议结合临床排查心肌缺血",
            confidence=0.83,
            findings=["II、III、aVF 导联 ST 段压低 0.5-1.0mm", "建议复查心肌酶"],
            disclaimer="AI 判读仅供心电图医师复核参考。",
        )
    return EcgResponse(
        requestId=_request_id("ECG", str(req.patientId or "X")),
        rhythm="窦性心律", heartRate=hr,
        diagnosis="正常心电图",
        confidence=0.95,
        findings=["各导联 P-QRS-T 波形正常", "未见明显 ST-T 改变"],
        disclaimer="AI 判读仅供心电图医师复核参考。",
    )


@app.post("/ai/medication-review", response_model=MedicationReviewResponse, tags=["合理用药"])
def medication_review(req: MedicationReviewRequest):
    """合理用药审核（规则 Mock：相互作用/过敏/特殊人群）。"""
    drugs = req.drugs or []
    joined = ",".join(drugs)
    issues: List[MedicationReviewItem] = []

    pairs = [
        (("华法林",), ("阿司匹林",), "华法林与抗血小板药物联用增加出血风险", "联用需监测 INR，评估获益/风险"),
        (("地高辛",), ("胺碘酮",), "胺碘酮可升高地高辛血药浓度", "联用时地高辛需减量并监测"),
        (("头孢",), ("左氧氟沙星",), "β-内酰胺类与喹诺酮类联用指征有限", "除非重症感染，建议单药治疗"),
    ]
    for a, b, msg, sug in pairs:
        if any(x in joined for x in a) and any(x in joined for x in b):
            issues.append(MedicationReviewItem(severity="HIGH", field="药物相互作用",
                                               message=msg, suggestion=sug))
    if "地塞米松" in joined:
        issues.append(MedicationReviewItem(severity="MEDIUM", field="停药管理",
                                           message="糖皮质激素不可骤停", suggestion="长期使用需逐步减量"))
    for al in (req.allergies or []):
        for d in drugs:
            if al and al in d:
                issues.append(MedicationReviewItem(severity="HIGH", field="过敏史",
                                                   message=f"患者对{al}过敏，处方含{d}", suggestion="请更换替代药物"))
    if req.patientAge is not None:
        if req.patientAge < 6 and any("左氧氟沙星" in d for d in drugs):
            issues.append(MedicationReviewItem(severity="HIGH", field="特殊人群",
                                               message="18岁以下禁用喹诺酮类", suggestion="请更换儿童适用抗菌药"))
        if req.patientAge >= 75 and any("华法林" in d for d in drugs):
            issues.append(MedicationReviewItem(severity="MEDIUM", field="特殊人群",
                                               message="老年患者华法林出血风险增高", suggestion="建议小剂量起始并加密监测"))
    passed = not any(i.severity == "HIGH" for i in issues)
    return MedicationReviewResponse(requestId=_request_id("MR"), passed=passed, issues=issues)


@app.get("/ai/health", tags=["运维"])
def health():
    return {"status": "ok", "service": "hospital-ai", "mode": "mock"}


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("main:app", host="0.0.0.0", port=8000, reload=True)
