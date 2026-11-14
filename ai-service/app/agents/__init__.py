# agents 包初始化
from .supervisor import ClinicalSupervisor
from .ecg_agent import ECGDianosisAgent
from .medical_record_agent import MedicalRecordAgent
from .followup_agent import FollowupAgent

__all__ = [
    "ClinicalSupervisor",
    "ECGDianosisAgent",
    "MedicalRecordAgent",
    "FollowupAgent",
]
