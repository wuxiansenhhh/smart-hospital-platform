from pydantic import BaseModel
from typing import List, Optional, Dict, Any
from datetime import datetime


class PredictRequest(BaseModel):
    file_path: str


class PredictResponse(BaseModel):
    model_id: str
    model_name: str
    prediction: Dict[str, Any]
    probabilities: Optional[List[float]] = None
    class_names: Optional[List[str]] = None
    confidence: Optional[float] = None
    processing_time_ms: float
    timestamp: datetime = datetime.now()


class ModelInfo(BaseModel):
    id: str
    name: str
    description: str
    version: str
    enabled: bool
    class_names: Optional[List[str]] = None
