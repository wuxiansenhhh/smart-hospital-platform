import yaml
import importlib
from app.models import ModelInfo


class ModelRegistry:
    def __init__(self, config_path: str):
        self.models = {}
        self.model_infos = {}
        self._load_config(config_path)

    def _load_config(self, config_path: str):
        with open(config_path, 'r', encoding='utf-8') as f:
            config = yaml.safe_load(f)

        for model_id, cfg in config.get('models', {}).items():
            if not cfg.get('enabled', False):
                continue

            self.model_infos[model_id] = ModelInfo(
                id=model_id,
                name=cfg['name'],
                description=cfg.get('description', ''),
                version=cfg.get('version', '1.0.0'),
                enabled=cfg.get('enabled', True),
                class_names=cfg.get('class_names', [])
            )

            try:
                predictor_class = getattr(importlib.import_module('app.predictor_ecg'), 'ECGPredictor')
                self.models[model_id] = predictor_class(cfg)
                print(f"  ✅ 模型 '{model_id}' 已注册")
            except Exception as e:
                print(f"  ❌ 模型 '{model_id}' 加载失败: {e}")

    def get_predictor(self, model_id: str):
        return self.models.get(model_id)

    def get_model_info(self, model_id: str):
        return self.model_infos.get(model_id)

    def list_models(self):
        return [info.dict() for info in self.model_infos.values() if info.enabled]
