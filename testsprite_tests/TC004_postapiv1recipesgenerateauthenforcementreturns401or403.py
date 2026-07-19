import requests

def test_post_api_v1_recipes_generate_auth_enforcement_returns_401_or_403():
    url = "http://localhost:8090/api/v1/recipes/generate"
    payload = {
        "ingredients": [{"name": "tomato", "quantity": 2, "unit": "piece"}],
        "language": "en",
        "servings": 2
    }
    headers_json = {
        "Content-Type": "application/json"
    }

    # Test missing X-API-Key header -> 401 MISSING_API_KEY
    try:
        response_missing_key = requests.post(url, json=payload, headers=headers_json, timeout=30)
    except requests.RequestException as e:
        raise AssertionError(f"Request failed for missing API key test: {e}")

    assert response_missing_key.status_code == 401, f"Expected 401 for missing API key, got {response_missing_key.status_code}"
    try:
        json_missing_key = response_missing_key.json()
    except ValueError:
        raise AssertionError("Response is not valid JSON for missing API key case")
    assert "error" in json_missing_key, "Missing 'error' in response for missing API key"
    assert json_missing_key["error"].get("code") == "MISSING_API_KEY", f"Expected error code MISSING_API_KEY, got {json_missing_key['error'].get('code')}"

    # Test incorrect X-API-Key header -> 403 INVALID_API_KEY
    headers_incorrect_key = {
        "Content-Type": "application/json",
        "X-API-Key": "invalid-key"
    }
    try:
        response_invalid_key = requests.post(url, json=payload, headers=headers_incorrect_key, timeout=30)
    except requests.RequestException as e:
        raise AssertionError(f"Request failed for invalid API key test: {e}")

    assert response_invalid_key.status_code == 403, f"Expected 403 for invalid API key, got {response_invalid_key.status_code}"
    try:
        json_invalid_key = response_invalid_key.json()
    except ValueError:
        raise AssertionError("Response is not valid JSON for invalid API key case")
    assert "error" in json_invalid_key, "Missing 'error' in response for invalid API key"
    assert json_invalid_key["error"].get("code") == "INVALID_API_KEY", f"Expected error code INVALID_API_KEY, got {json_invalid_key['error'].get('code')}"

test_post_api_v1_recipes_generate_auth_enforcement_returns_401_or_403()