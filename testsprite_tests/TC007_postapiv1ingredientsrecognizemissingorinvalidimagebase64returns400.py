import requests

def test_postapiv1ingredientsrecognizemissingorinvalidimagebase64returns400():
    base_url = "http://localhost:8090"
    url = f"{base_url}/api/v1/ingredients/recognize"
    headers = {
        "X-API-Key": "dev-mock-key",
        "Content-Type": "application/json"
    }
    timeout = 30

    # Case 1: imageBase64 missing
    payload_missing = {}
    response_missing = requests.post(url, json=payload_missing, headers=headers, timeout=timeout)
    assert response_missing.status_code == 400, f"Expected 400 but got {response_missing.status_code} for missing imageBase64"
    error_missing = response_missing.json().get("error", {})
    assert error_missing.get("code") == "MISSING_IMAGE", f"Expected error code MISSING_IMAGE but got {error_missing.get('code')}"

    # Case 2: imageBase64 empty string
    payload_empty = {"imageBase64": ""}
    response_empty = requests.post(url, json=payload_empty, headers=headers, timeout=timeout)
    assert response_empty.status_code == 400, f"Expected 400 but got {response_empty.status_code} for empty imageBase64"
    error_empty = response_empty.json().get("error", {})
    assert error_empty.get("code") == "MISSING_IMAGE", f"Expected error code MISSING_IMAGE but got {error_empty.get('code')}"

    # Case 3: imageBase64 invalid base64 string
    payload_invalid = {"imageBase64": "invalid@@base64$$string"}
    response_invalid = requests.post(url, json=payload_invalid, headers=headers, timeout=timeout)
    assert response_invalid.status_code == 400, f"Expected 400 but got {response_invalid.status_code} for invalid base64"
    error_invalid = response_invalid.json().get("error", {})
    assert error_invalid.get("code") == "INVALID_BASE64", f"Expected error code INVALID_BASE64 but got {error_invalid.get('code')}"

test_postapiv1ingredientsrecognizemissingorinvalidimagebase64returns400()