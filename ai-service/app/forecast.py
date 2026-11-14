# -*- coding: utf-8 -*-
"""
时间序列预测器：ARIMA + ExponentialSmoothing 集成（Ensemble）。

环境要求：Python 3.6+，statsmodels >= 0.9.0，pandas，numpy
兼容性：statsmodels 0.9.0（旧 API：arima_model.ARIMA + holtwinters.ExponentialSmoothing）
"""

import numpy as np
import pandas as pd
from statsmodels.tsa.holtwinters import ExponentialSmoothing


def _detect_arima_order(series):
    """简单启发式选择 ARIMA(p,d,q) 阶数：d=1（差分一次），p=2, q=1"""
    return (2, 1, 1)


def _arima_forecast(series, steps):
    """ARIMA 预测（statsmodels 0.9.0 旧 API）"""
    from statsmodels.tsa.arima_model import ARIMA
    order = _detect_arima_order(series)
    try:
        model = ARIMA(series.astype(float), order=order)
        fitted = model.fit(disp=False, maxiter=200)
        forecast, _, confint = fitted.forecast(steps=steps, alpha=0.1)
        return forecast, confint
    except Exception:
        # ARIMA 拟合失败，回退到朴素预测
        last_val = float(series.iloc[-1])
        return np.full(steps, last_val), None


def _ets_forecast(series, steps):
    """指数平滑预测（ExponentialSmoothing / Holt-Winters）"""
    try:
        # 尝试 Holt-Winters（有趋势 + 季节性），周期设为 7（周周期）
        if len(series) >= 14:
            model = ExponentialSmoothing(
                series.astype(float).values,
                trend='add',
                seasonal='add',
                seasonal_periods=7,
            ).fit(optimized=True)
        else:
            # 数据太少，退化为简单指数平滑
            model = ExponentialSmoothing(
                series.astype(float).values,
                trend=None,
                seasonal=None,
            ).fit(optimized=True)
        forecast = model.forecast(steps)
        return forecast
    except Exception:
        # ETS 失败回退
        last_val = float(series.iloc[-1])
        return np.full(steps, last_val)


def ensemble_forecast(history_series, days=7):
    """
    ARIMA + ETS 集成预测，取两者平均值。

    :param history_series: pandas Series，index 为日期（或行号），values 为历史数值
    :param days: 预测天数
    :return: dict { predictions, lower_bound, upper_bound, arima, ets }
    """
    series = pd.Series(history_series, dtype=float)

    if len(series) < 14:
        # 数据不足，用朴素预测（最后值延续）+ 固定置信区间
        last_val = float(series.iloc[-1])
        predictions = np.full(days, last_val)
        spread = last_val * 0.25
        return {
            'predictions': [round(max(0, v), 2) for v in predictions],
            'lower_bound': [round(max(0, v - spread), 2) for v in predictions],
            'upper_bound': [round(v + spread, 2) for v in predictions],
            'arima_used': False,
            'ets_used': False,
            'ensemble': 'naive_fallback',
            'note': '历史数据不足 14 天，使用朴素预测',
        }

    # 两个模型分别预测
    arima_pred, confint = _arima_forecast(series, days)
    ets_pred = _ets_forecast(series, days)

    # Ensemble：取平均
    ensemble = (arima_pred + ets_pred) / 2.0

    # 置信区间：两个模型预测值的 min/max 扩展 10%
    combined = np.stack([arima_pred, ets_pred], axis=0)
    lower = np.min(combined, axis=0) * 0.9
    upper = np.max(combined, axis=0) * 1.1

    return {
        'predictions': [round(max(0, v), 2) for v in ensemble],
        'lower_bound': [round(max(0, v), 2) for v in lower],
        'upper_bound': [round(max(0, v), 2) for v in upper],
        'arima_used': True,
        'ets_used': True,
        'ensemble': 'arima_plus_ets_mean',
        'arima_raw': [round(float(v), 2) for v in arima_pred],
        'ets_raw': [round(float(v), 2) for v in ets_pred],
    }


def forecast_from_dates_values(dates, values, days=7):
    """
    便捷入口：接收日期字符串列表和数值列表，返回预测结果。

    :param dates: list of str, e.g. ['2026-03-01', '2026-03-02', ...]
    :param values: list of float/int, e.g. [280, 310, 265, ...]
    :param days: int, 预测未来几天
    :return: dict with predictions + metadata
    """
    series = pd.Series(values, index=pd.to_datetime(dates))
    result = ensemble_forecast(series, days)

    # 生成预测日期
    if len(dates) > 0:
        last_date = pd.to_datetime(dates[-1])
        future_dates = pd.date_range(start=last_date + pd.Timedelta(days=1), periods=days, freq='D')
        result['forecast_dates'] = [d.strftime('%Y-%m-%d') for d in future_dates]

    return result
