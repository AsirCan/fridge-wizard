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
        assert False, f"Request to {url} failed: {e}"

    assert response.status_code == 200, f"Expected status code 200, got {response.status_code}"
    
    try:
        json_data = response.json()
    except ValueError:
        assert False, "Response is not valid JSON"
    
    assert "status" in json_data, "Response JSON missing 'status'"
    assert json_data["status"] == "ok", f"Expected status 'ok', got '{json_data['status']}'"
    assert "service" in json_data, "Response JSON missing 'service'"
    assert json_data["service"] == "fridge-wizard-qa-mock", f"Expected service 'fridge-wizard-qa-mock', got '{json_data['service']}'"
    assert "schemaVersion" in json_data, "Response JSON missing 'schemaVersion'"
    assert json_data["schemaVersion"] == "recipe-v1", f"Expected schemaVersion 'recipe-v1', got '{json_data['schemaVersion']}'"

test_get_health_endpoint_returns_ok_status()