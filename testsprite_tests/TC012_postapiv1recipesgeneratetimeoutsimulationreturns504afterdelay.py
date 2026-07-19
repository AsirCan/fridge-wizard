import requests
import time

def test_post_api_v1_recipes_generate_timeout_simulation_returns_504_after_delay():
    base_url = "http://localhost:8090"
    url = f"{base_url}/api/v1/recipes/generate"
    headers = {
        "Content-Type": "application/json",
        "X-API-Key": "dev-mock-key",
        "X-Debug-Simulate": "timeout"
    }
    payload = {
        "ingredients": [{"name": "tomato", "quantity": 2, "unit": "adet"}],
        "language": "en",
        "servings": 2
    }
    timeout_seconds = 15

    start_time = time.time()
    try:
        response = requests.post(url, json=payload, headers=headers, timeout=timeout_seconds)
    except requests.exceptions.ReadTimeout:
        # If timeout happens differently, consider it a test fail because server should respond within 15 seconds
        assert False, f"Request timed out after {timeout_seconds} seconds unexpectedly"
    elapsed_time = time.time() - start_time

    # Assert response status code is 504 UPSTREAM_TIMEOUT
    assert response.status_code == 504, f"Expected status 504 but got {response.status_code}"

    # Assert the response body matches the standard error JSON shape with 'error' key having 'code' and 'message'
    try:
        json_body = response.json()
    except Exception as e:
        assert False, f"Response body is not valid JSON: {e}"

    assert "error" in json_body, "Error key missing in response JSON"
    error = json_body["error"]
    assert "code" in error, "Error code missing in error object"
    assert isinstance(error["code"], str), "Error code should be a string"
    assert "message" in error, "Error message missing in error object"
    assert isinstance(error["message"], str), "Error message should be a string"

    # Assert that the delay was at least about 2 seconds (allow some margin)
    assert elapsed_time >= 1.5, f"Response delay too short: {elapsed_time:.2f}s, expected at least ~2 seconds"

test_post_api_v1_recipes_generate_timeout_simulation_returns_504_after_delay()