import pandas as pd

from agent_1_bias_detection.metrics_calculator import MetricsCalculator


def test_compute_all_metrics_returns_expected_shape():
    dataset = pd.DataFrame(
        [
            {"gender": "M", "income": 100, "score": 700, "target": 1},
            {"gender": "F", "income": 80, "score": 620, "target": 0},
            {"gender": "M", "income": 90, "score": 680, "target": 1},
            {"gender": "F", "income": 110, "score": 710, "target": 1},
        ]
    )

    calculator = MetricsCalculator()
    model = calculator.train_fallback_model(dataset, ["gender"], "target")
    metrics = calculator.compute_all_metrics(dataset, model, ["gender"], "target")

    assert "overall_fairness_status" in metrics
    assert "gender_metrics" in metrics
    assert isinstance(metrics["affected_groups"], list)
