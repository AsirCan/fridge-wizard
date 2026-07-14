import requests
import base64

def test_postapiv1ingredientsrecognizepayloadtoolargereturns413():
    url = "http://localhost:8090/api/v1/ingredients/recognize"
    headers = {
        "X-API-Key": "dev-mock-key",
        "Content-Type": "application/json"
    }
    # Generate a base64 string whose decoded size exceeds 4MB (4 * 1024 * 1024 = 4,194,304 bytes)
    # Base64 encodes 3 bytes as 4 chars, so encoded size would be roughly 4/3 of decoded size.
    # To exceed 4MB decoded, we need an encoded string larger than 5,592,405 chars roughly.
    decoded_size_exceed = 4 * 1024 * 1024 + 1  # 4,194,305 bytes
    # Create binary data of repeated pattern
    binary_data = b"A" * decoded_size_exceed
    # Encode to base64 string
    encoded_str = base64.b64encode(binary_data).decode("ascii")

    json_payload = {
        "imageBase64": encoded_str
    }
    
    try:
        response = requests.post(url, headers=headers, json=json_payload, timeout=30)
    except requests.RequestException as e:
        assert False, f"Request failed: {e}"

    # Assert status code 413
    assert response.status_code == 413, f"Expected status code 413, got {response.status_code}"

    try:
        error_response = response.json()
    except ValueError:
        assert False, "Response is not valid JSON"

    # Assert error JSON shape and code
    assert "error" in error_response, "Response JSON missing 'error' key"
    error = error_response["error"]
    assert isinstance(error, dict), "'error' should be a dict"
    assert "code" in error and "message" in error, "'error' missing 'code' or 'message' keys"
    assert error["code"] == "PAYLOAD_TOO_LARGE", f"Expected error code PAYLOAD_TOO_LARGE, got {error['code']}"

test_postapiv1ingredientsrecognizepayloadtoolargereturns413()