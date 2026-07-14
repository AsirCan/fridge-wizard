import requests

BASE_URL = "http://localhost:8090"
HEADERS = {
    "X-API-Key": "dev-mock-key",
    "Content-Type": "application/json"
}
TIMEOUT = 30
ENDPOINT = "/api/v1/recipes/generate"
URL = BASE_URL + ENDPOINT

def test_postapiv1recipesgenerateinvalidpayloadreturnsappropriate400errors():
    test_cases = [
        # Empty ingredients
        (
            {"ingredients": [], "language": "en", "servings": 2},
            "EMPTY_INGREDIENTS"
        ),
        # Too many ingredients (51 items)
        (
            {
                "ingredients": [{"name": f"Ingredient{i+1}"} for i in range(51)],
                "language": "en",
                "servings": 2
            },
            "TOO_MANY_INGREDIENTS"
        ),
        # Invalid ingredient names: empty string
        (
            {"ingredients": [{"name": ""}], "language": "en", "servings": 2},
            "INVALID_INGREDIENT_NAME"
        ),
        # Invalid ingredient names: more than 80 chars
        (
            {"ingredients": [{"name": "a"*81}], "language": "en", "servings": 2},
            "INVALID_INGREDIENT_NAME"
        ),
        # Negative quantity (negative number)
        (
            {"ingredients": [{"name": "tomato", "quantity": -1}], "language": "en", "servings": 2},
            "NEGATIVE_QUANTITY"
        ),
        # Negative quantity (zero)
        (
            {"ingredients": [{"name": "tomato", "quantity": 0}], "language": "en", "servings": 2},
            "NEGATIVE_QUANTITY"
        ),
        # Negative quantity (not a number)
        (
            {"ingredients": [{"name": "tomato", "quantity": "abc"}], "language": "en", "servings": 2},
            "NEGATIVE_QUANTITY"
        ),
        # Unknown unit
        (
            {"ingredients": [{"name": "tomato", "quantity": 1, "unit": "unknown_unit"}], "language": "en", "servings": 2},
            "UNKNOWN_UNIT"
        ),
        # Unsupported language
        (
            {"ingredients": [{"name": "tomato"}], "language": "fr", "servings": 2},
            "UNSUPPORTED_LANGUAGE"
        ),
        # Invalid servings: zero
        (
            {"ingredients": [{"name": "tomato"}], "language": "en", "servings": 0},
            "INVALID_SERVINGS"
        ),
        # Invalid servings: negative
        (
            {"ingredients": [{"name": "tomato"}], "language": "en", "servings": -1},
            "INVALID_SERVINGS"
        ),
        # Invalid servings: >12
        (
            {"ingredients": [{"name": "tomato"}], "language": "en", "servings": 13},
            "INVALID_SERVINGS"
        ),
        # Invalid servings: not integer
        (
            {"ingredients": [{"name": "tomato"}], "language": "en", "servings": 2.5},
            "INVALID_SERVINGS"
        ),
        # Invalid maxTimeMinutes: below 5
        (
            {"ingredients": [{"name": "tomato"}], "language": "en", "servings": 2, "maxTimeMinutes": 4},
            "INVALID_MAX_TIME"
        ),
        # Invalid maxTimeMinutes: above 480
        (
            {"ingredients": [{"name": "tomato"}], "language": "en", "servings": 2, "maxTimeMinutes": 481},
            "INVALID_MAX_TIME"
        ),
        # Invalid maxTimeMinutes: non-integer
        (
            {"ingredients": [{"name": "tomato"}], "language": "en", "servings": 2, "maxTimeMinutes": "sixty"},
            "INVALID_MAX_TIME"
        )
    ]

    for payload, expected_error_code in test_cases:
        try:
            response = requests.post(URL, headers=HEADERS, json=payload, timeout=TIMEOUT)
        except requests.RequestException as e:
            raise AssertionError(f"Request failed: {e}")

        assert response.status_code == 400, f"Expected status 400, got {response.status_code} for payload {payload}"

        try:
            json_resp = response.json()
        except ValueError:
            raise AssertionError(f"Response is not valid JSON for payload {payload}")

        assert "error" in json_resp and "code" in json_resp["error"], f"Missing error code in response for payload {payload}"
        actual_error_code = json_resp["error"]["code"]
        assert actual_error_code == expected_error_code, f"Expected error code '{expected_error_code}', got '{actual_error_code}' for payload {payload}"

test_postapiv1recipesgenerateinvalidpayloadreturnsappropriate400errors()