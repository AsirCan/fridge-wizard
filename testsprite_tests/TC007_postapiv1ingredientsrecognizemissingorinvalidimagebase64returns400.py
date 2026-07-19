import requests

def test_postapiv1ingredientsrecognizemissingorinvalidimagebase64returns400():
    base_url = "http://localhost:8090"
    endpoint = "/api/v1/ingredients/recognize"
    url = base_url + endpoint
    headers = {
        "X-API-Key": "dev-mock-key",
        "Content-Type": "application/json",
    }
    timeout = 30  # seconds

    # Test 1: Missing imageBase64 field (empty JSON body)
    payload_missing = {}
    response_missing = requests.post(url, headers=headers, json=payload_missing, timeout=timeout)
    assert response_missing.status_code == 400, f"Expected 400, got {response_missing.status_code}"
    resp_json_missing = response_missing.json()
    assert "error" in resp_json_missing, "Response JSON missing 'error' key"
    assert resp_json_missing["error"].get("code") == "MISSING_IMAGE", f"Expected error code MISSING_IMAGE, got {resp_json_missing['error'].get('code')}"

    # Test 2: imageBase64 field is empty string
    payload_empty = {"imageBase64": ""}
    response_empty = requests.post(url, headers=headers, json=payload_empty, timeout=timeout)
    assert response_empty.status_code == 400, f"Expected 400, got {response_empty.status_code}"
    resp_json_empty = response_empty.json()
    assert "error" in resp_json_empty, "Response JSON missing 'error' key"
    assert resp_json_empty["error"].get("code") == "MISSING_IMAGE", f"Expected error code MISSING_IMAGE, got {resp_json_empty['error'].get('code')}"

    # Test 3: imageBase64 field with invalid base64 data (non-base64 string)
    payload_invalid_base64 = {"imageBase64": "!!!not_base64_data@@@"}
    response_invalid = requests.post(url, headers=headers, json=payload_invalid_base64, timeout=timeout)
    assert response_invalid.status_code == 400, f"Expected 400, got {response_invalid.status_code}"
    resp_json_invalid = response_invalid.json()
    assert "error" in resp_json_invalid, "Response JSON missing 'error' key"
    assert resp_json_invalid["error"].get("code") == "INVALID_BASE64", f"Expected error code INVALID_BASE64, got {resp_json_invalid['error'].get('code')}"

test_postapiv1ingredientsrecognizemissingorinvalidimagebase64returns400()