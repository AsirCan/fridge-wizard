import requests

def test_postapiv1recipesgenerateratelimitsimulationreturns429():
    base_url = "http://localhost:8090"
    endpoint = "/api/v1/recipes/generate"
    url = base_url + endpoint
    headers = {
        "X-API-Key": "dev-mock-key",
        "Content-Type": "application/json",
        "X-Debug-Simulate": "rate-limit"
    }
    # Payload with minimal valid contents to trigger the endpoint logic, though it should be ignored due to debug header
    json_payload = {
        "ingredients": [{"name": "tomato"}],
        "language": "en",
        "servings": 1
    }
    try:
        response = requests.post(url, json=json_payload, headers=headers, timeout=30)
    except requests.RequestException as e:
        assert False, f"Request failed: {e}"

    assert response.status_code == 429, f"Expected status code 429, got {response.status_code}"
    try:
        resp_json = response.json()
    except ValueError:
        assert False, "Response is not valid JSON"

    # Validate error code and message in response body according to error shape
    assert "error" in resp_json, "Response JSON missing 'error' key"
    error = resp_json["error"]
    assert error.get("code") == "RATE_LIMITED", f"Expected error code 'RATE_LIMITED', got {error.get('code')}"
    assert "message" in error and isinstance(error["message"], str) and error["message"], "Error message missing or empty"

    # Validate presence and format of Retry-After header
    assert "Retry-After" in response.headers, "Response missing Retry-After header"
    retry_after = response.headers["Retry-After"]
    # Retry-After can be seconds or HTTP-date, check non-empty string
    assert retry_after.strip(), "Retry-After header is empty"

test_postapiv1recipesgenerateratelimitsimulationreturns429()