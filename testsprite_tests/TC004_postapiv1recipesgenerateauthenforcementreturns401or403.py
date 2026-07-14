import requests

BASE_URL = "http://localhost:8090"
ENDPOINT = "/api/v1/recipes/generate"
TIMEOUT = 30

def test_postapiv1recipesgenerateauthenforcementreturns401or403():
    url = BASE_URL + ENDPOINT
    payload = {
        "ingredients": [{"name": "tomato"}],
        "language": "en",
        "servings": 2
    }
    headers_missing_key = {
        "Content-Type": "application/json"
    }
    headers_wrong_key = {
        "Content-Type": "application/json",
        "X-API-Key": "wrong-key"
    }

    # Test missing API key - expect 401 MISSING_API_KEY
    try:
        response = requests.post(url, json=payload, headers=headers_missing_key, timeout=TIMEOUT)
    except requests.RequestException as e:
        assert False, f"Request failed: {e}"
    assert response.status_code == 401, f"Expected 401 but got {response.status_code}"
    json_resp = response.json()
    assert "error" in json_resp, "Response missing 'error' field"
    assert json_resp["error"].get("code") == "MISSING_API_KEY", f"Expected error code MISSING_API_KEY, got {json_resp['error'].get('code')}"

    # Test invalid API key - expect 403 INVALID_API_KEY
    try:
        response = requests.post(url, json=payload, headers=headers_wrong_key, timeout=TIMEOUT)
    except requests.RequestException as e:
        assert False, f"Request failed: {e}"
    assert response.status_code == 403, f"Expected 403 but got {response.status_code}"
    json_resp = response.json()
    assert "error" in json_resp, "Response missing 'error' field"
    assert json_resp["error"].get("code") == "INVALID_API_KEY", f"Expected error code INVALID_API_KEY, got {json_resp['error'].get('code')}"

test_postapiv1recipesgenerateauthenforcementreturns401or403()