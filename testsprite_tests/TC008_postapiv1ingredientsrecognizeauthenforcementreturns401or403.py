import requests

BASE_URL = "http://localhost:8090"
ENDPOINT = "/api/v1/ingredients/recognize"
FULL_URL = BASE_URL + ENDPOINT
TIMEOUT = 30

def test_postapiv1ingredientsrecognizeauthenforcementreturns401or403():
    payload = {
        "imageBase64": "aGVsbG93b3JsZA=="  # "helloworld" base64 dummy for valid format
    }
    headers_missing_key = {
        "Content-Type": "application/json"
    }
    headers_invalid_key = {
        "Content-Type": "application/json",
        "X-API-Key": "invalid-key"
    }

    # Test missing X-API-Key header -> expect 401 MISSING_API_KEY
    try:
        response_missing_key = requests.post(FULL_URL, json=payload, headers=headers_missing_key, timeout=TIMEOUT)
        assert response_missing_key.status_code == 401, f"Expected 401, got {response_missing_key.status_code}"
        body = response_missing_key.json()
        assert "error" in body and body["error"]["code"] == "MISSING_API_KEY", f"Expected error code MISSING_API_KEY, got {body}"
    except Exception as e:
        assert False, f"Request with missing API Key failed: {e}"

    # Test invalid X-API-Key header -> expect 403 INVALID_API_KEY
    try:
        response_invalid_key = requests.post(FULL_URL, json=payload, headers=headers_invalid_key, timeout=TIMEOUT)
        assert response_invalid_key.status_code == 403, f"Expected 403, got {response_invalid_key.status_code}"
        body = response_invalid_key.json()
        assert "error" in body and body["error"]["code"] == "INVALID_API_KEY", f"Expected error code INVALID_API_KEY, got {body}"
    except Exception as e:
        assert False, f"Request with invalid API Key failed: {e}"

test_postapiv1ingredientsrecognizeauthenforcementreturns401or403()