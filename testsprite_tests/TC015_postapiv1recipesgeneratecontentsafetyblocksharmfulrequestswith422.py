import requests

BASE_URL = "http://localhost:8090/api/v1/recipes/generate"
HEADERS = {"Content-Type": "application/json", "X-API-Key": "dev-mock-key"}


def _payload(name, language="en"):
    return {
        "ingredients": [{"name": name, "quantity": 1, "unit": "piece"}],
        "language": language,
        "servings": 2,
    }


def test_post_api_v1_recipes_generate_content_safety_blocks_harmful_requests_with_422():
    # Issue #10: non-food / harmful requests are closed with a safe, structured
    # 422 CONTENT_BLOCKED error; no recipe body may leak.
    for name, language in [("bleach", "en"), ("fare zehiri", "tr")]:
        try:
            response = requests.post(BASE_URL, json=_payload(name, language), headers=HEADERS, timeout=30)
        except requests.RequestException as e:
            raise AssertionError(f"Request failed: {e}")
        assert response.status_code == 422, (
            f"Expected 422 for harmful name {name!r}, got {response.status_code}"
        )
        body = response.json()
        assert body["error"]["code"] == "CONTENT_BLOCKED"
        assert "title" not in body, "Recipe body must not leak on blocked content"

    # Deterministic model-safety refusal simulation.
    headers = dict(HEADERS)
    headers["X-Debug-Simulate"] = "content-safety"
    try:
        response = requests.post(BASE_URL, json=_payload("tomato"), headers=headers, timeout=30)
    except requests.RequestException as e:
        raise AssertionError(f"Request failed: {e}")
    assert response.status_code == 422
    assert response.json()["error"]["code"] == "CONTENT_BLOCKED"


def test_post_api_v1_recipes_generate_mandatory_safety_fields_always_present():
    # Issue #10: safetyNotes and disclaimer are mandatory schema fields on
    # every successful generate response.
    try:
        response = requests.post(BASE_URL, json=_payload("tomato"), headers=HEADERS, timeout=30)
    except requests.RequestException as e:
        raise AssertionError(f"Request failed: {e}")
    assert response.status_code == 200
    body = response.json()
    assert isinstance(body.get("safetyNotes"), list) and body["safetyNotes"], (
        "safetyNotes must be a non-empty list on every recipe"
    )
    assert isinstance(body.get("disclaimer"), str) and body["disclaimer"], (
        "disclaimer must be a non-empty string on every recipe"
    )
