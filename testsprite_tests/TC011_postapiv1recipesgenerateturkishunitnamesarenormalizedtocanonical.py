import requests

base_url = "http://localhost:8090"
endpoint = "/api/v1/recipes/generate"
headers = {
    "X-API-Key": "dev-mock-key",
    "Content-Type": "application/json"
}
timeout = 30

def test_postapiv1recipesgenerateturkishunitnamesarenormalizedtocanonical():
    localized_units = [
        ("bardak", "cup"),
        ("su bardağı", "cup"),
        ("yemek kaşığı", "tbsp"),
        ("çay kaşığı", "tsp"),
        ("adet", "piece"),
        ("tane", "piece"),
        ("diş", "clove"),
        ("dilim", "slice"),
        ("demet", "bunch"),
        ("gram", "g"),
        ("litre", "l")
    ]

    # Prepare ingredients with localized Turkish/English units
    ingredients = []
    quantity = 1
    for local_unit, canonical_unit in localized_units:
        ingredients.append({"name": f"ingredient-{local_unit}", "quantity": quantity, "unit": local_unit})
        quantity += 1

    # Add a known unit in English to verify it remains as is (optional)
    ingredients.append({"name": "ingredient-cup", "quantity": 1, "unit": "cup"})

    # Valid request with localized units
    payload = {
        "ingredients": ingredients,
        "language": "tr",
        "servings": 2
    }

    # Send valid request and verify canonical units in response
    response = requests.post(
        base_url + endpoint,
        headers=headers,
        json=payload,
        timeout=timeout
    )
    assert response.status_code == 200, f"Expected 200 OK but got {response.status_code}"
    data = response.json()
    assert "usedIngredients" in data and isinstance(data["usedIngredients"], list), "Response missing or invalid usedIngredients"
    used_ingredients = data["usedIngredients"]

    # Check each usedIngredient matches the canonical unit corresponding to the input localized unit
    for input_ingredient in ingredients:
        name = input_ingredient["name"]
        # Find the matching usedIngredient by name
        matched = next((u for u in used_ingredients if u.get("name") == name), None)
        assert matched is not None, f"Used ingredient for {name} not found in response"
        # Find the canonical unit for the ingredient
        input_unit = input_ingredient["unit"]
        canonical_unit = None
        for loc_unit, can_unit in localized_units:
            if loc_unit == input_unit:
                canonical_unit = can_unit
                break
        if input_unit == "cup":
            canonical_unit = "cup"

        assert canonical_unit is not None, f"Canonical unit not found for input unit {input_unit}"
        # Assert the usedIngredient unit is the canonical unit
        assert "unit" in matched, f"Used ingredient {name} missing unit"
        assert matched["unit"] == canonical_unit, f"For ingredient {name} unit expected '{canonical_unit}' but got '{matched['unit']}'"

    # Test unknown unit 'kutu' returns 400 UNKNOWN_UNIT error
    unknown_unit_payload = {
        "ingredients": [{"name": "unknown-unit-ingredient", "quantity": 1, "unit": "kutu"}],
        "language": "tr",
        "servings": 1
    }
    response_unknown = requests.post(
        base_url + endpoint,
        headers=headers,
        json=unknown_unit_payload,
        timeout=timeout
    )
    assert response_unknown.status_code == 400, f"Expected 400 for unknown unit but got {response_unknown.status_code}"
    err = response_unknown.json().get("error")
    assert err is not None, "Error details missing in unknown unit response"
    assert err.get("code") == "UNKNOWN_UNIT", f"Expected error code UNKNOWN_UNIT but got {err.get('code')}"

test_postapiv1recipesgenerateturkishunitnamesarenormalizedtocanonical()