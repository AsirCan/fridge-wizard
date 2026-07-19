import requests
import json

def test_postapiv1ingredientsrecognizepayloadtoolargereturns413():
    url = "http://localhost:8090/api/v1/ingredients/recognize"
    headers = {
        "X-API-Key": "dev-mock-key",
        "Content-Type": "application/json"
    }
    # Construct base64 string that decodes to just over 4MB (4 * 1024 * 1024 = 4194304 bytes)
    # Base64 string length must be about 4 * 1024 * 1024 * 4 / 3 = 5592405 characters
    # Using 'Q' as each character ('Q' decodes to 'A')
    base64_length = 5592405
    base64_str = 'Q' * base64_length

    payload_dict = {"imageBase64": base64_str}
    payload = json.dumps(payload_dict)

    try:
        response = requests.post(
            url,
            headers=headers,
            data=payload,
            timeout=(10, 90)
        )
    except requests.RequestException as e:
        raise AssertionError(f"Request failed: {e}")

    assert response.status_code == 413, f"Expected status code 413 but got {response.status_code}"
    try:
        json_response = response.json()
    except Exception as e:
        raise AssertionError(f"Response is not valid JSON: {e}")

    error = json_response.get("error")
    assert error is not None, "Response JSON missing 'error' field"
    assert error.get("code") == "PAYLOAD_TOO_LARGE", f"Expected error.code 'PAYLOAD_TOO_LARGE' but got {error.get('code')}"

test_postapiv1ingredientsrecognizepayloadtoolargereturns413()
