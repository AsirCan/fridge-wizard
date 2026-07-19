import requests

def test_postapiv1recipesgenerateratelimitsimulationreturns429():
    url = "http://localhost:8090/api/v1/recipes/generate"
    headers = {
        "X-API-Key": "dev-mock-key",
        "Content-Type": "application/json",
        "X-Debug-Simulate": "rate-limit"
    }
    payload = {
        "ingredients": [{"name": "tomato", "quantity": 2, "unit": "piece"}],
        "language": "en",
        "servings": 2
    }

    timeout_seconds = 30
    response = None
    try:
        response = requests.post(url, headers=headers, json=payload, timeout=timeout_seconds)
    except requests.RequestException as e:
        assert False, f"Request failed: {e}"

    assert response is not None, "No response received"
    assert response.status_code == 429, f"Expected status code 429, got {response.status_code}"
    # response should have JSON body with error code RATE_LIMITED
    try:
        body = response.json()
    except ValueError:
        assert False, "Response body is not valid JSON"

    assert "error" in body, "Response JSON missing 'error' key"
    assert "code" in body["error"], "Response error object missing 'code' key"
    assert body["error"]["code"] == "RATE_LIMITED", f"Expected error code 'RATE_LIMITED', got {body['error']['code']}"

    # Retry-After header must be present and be a positive integer (seconds to wait)
    assert "Retry-After" in response.headers, "Response missing 'Retry-After' header"
    retry_after = response.headers["Retry-After"]
    # Validate Retry-After is a positive integer or HTTP-date string; here we check if it can be integer > 0
    try:
        retry_after_int = int(retry_after)
        assert retry_after_int > 0, f"Retry-After header value should be positive integer but got {retry_after_int}"
    except ValueError:
        # Not an int; could be HTTP-date, so just check it's non-empty string
        assert isinstance(retry_after, str) and len(retry_after) > 0, "Retry-After header is invalid"

test_postapiv1recipesgenerateratelimitsimulationreturns429()