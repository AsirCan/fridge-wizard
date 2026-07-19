import requests

def test_post_apiv1_ingredients_recognize_auth_enforcement_returns_401_or_403():
    base_url = "http://localhost:8090"
    url = f"{base_url}/api/v1/ingredients/recognize"
    payload = {
        "imageBase64": "VGhpcyBpcyBhIHRlc3QgaW1hZ2U=",  # dummy valid base64 string 'This is a test image'
        "language": "en"
    }
    headers_json = {
        "Content-Type": "application/json"
    }
    timeout = 30

    # Case 1: Missing X-API-Key header -> expect 401 MISSING_API_KEY
    response1 = requests.post(url, json=payload, headers=headers_json, timeout=timeout)
    assert response1.status_code == 401, f"Expected 401 but got {response1.status_code}"
    json1 = response1.json()
    assert "error" in json1, "Missing error in response"
    assert json1["error"].get("code") == "MISSING_API_KEY", f"Expected error code MISSING_API_KEY but got {json1['error'].get('code')}"

    # Case 2: Invalid X-API-Key header -> expect 403 INVALID_API_KEY
    headers_invalid_key = {
        "Content-Type": "application/json",
        "X-API-Key": "invalid-key"
    }
    response2 = requests.post(url, json=payload, headers=headers_invalid_key, timeout=timeout)
    assert response2.status_code == 403, f"Expected 403 but got {response2.status_code}"
    json2 = response2.json()
    assert "error" in json2, "Missing error in response"
    assert json2["error"].get("code") == "INVALID_API_KEY", f"Expected error code INVALID_API_KEY but got {json2['error'].get('code')}"

test_post_apiv1_ingredients_recognize_auth_enforcement_returns_401_or_403()