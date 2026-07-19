import requests

def test_get_health_endpoint_returns_ok_status():
    url = "http://localhost:8090/health"
    headers = {
        "Accept": "application/json"
    }
    try:
        response = requests.get(url, headers=headers, timeout=30)
        response.raise_for_status()
    except requests.RequestException as e:
        assert False, f"GET /health request failed: {e}"

    assert response.status_code == 200, f"Expected status code 200, got {response.status_code}"

    try:
        json_body = response.json()
    except ValueError as e:
        assert False, "Response body is not valid JSON"

    assert json_body.get("status") == "ok", f"Expected status 'ok', got {json_body.get('status')}"
    assert json_body.get("service") == "fridge-wizard-qa-mock", f"Expected service 'fridge-wizard-qa-mock', got {json_body.get('service')}"
    assert json_body.get("schemaVersion") == "recipe-v1", f"Expected schemaVersion 'recipe-v1', got {json_body.get('schemaVersion')}"

test_get_health_endpoint_returns_ok_status()