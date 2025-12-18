#!/usr/bin/env python3
"""
Zoom SDK JWT Token Generator
Generates a long-lived JWT token valid until year 2100.

Usage:
    1. Copy ../.env.sample to ../.env and fill in your Zoom SDK credentials
    2. Run: python generate_jwt.py
    3. Copy the generated JWT token to your device_config.json
"""

import hmac
import hashlib
import base64
import json
import os
import sys
import time
from pathlib import Path

try:
    from dotenv import load_dotenv
except ImportError:
    print("Error: python-dotenv not installed. Run: pip install python-dotenv")
    sys.exit(1)

# Load environment variables from .env file in project root
env_path = Path(__file__).parent.parent / ".env"
load_dotenv(env_path)

# Get Zoom SDK credentials from environment
SDK_KEY = os.getenv("ZOOM_SDK_KEY")
SDK_SECRET = os.getenv("ZOOM_SDK_SECRET")

if not SDK_KEY or not SDK_SECRET:
    print("Error: ZOOM_SDK_KEY and ZOOM_SDK_SECRET must be set in .env file")
    print(f"Looking for .env at: {env_path}")
    print("\nCreate a .env file with:")
    print("  ZOOM_SDK_KEY=your_sdk_key_here")
    print("  ZOOM_SDK_SECRET=your_sdk_secret_here")
    print("\nGet these from: https://marketplace.zoom.us/ -> Develop -> Build App -> Meeting SDK")
    sys.exit(1)


def base64url_encode(data):
    """Encode data as base64url (URL-safe base64 without padding)."""
    if isinstance(data, str):
        data = data.encode('utf-8')
    return base64.urlsafe_b64encode(data).rstrip(b'=').decode('utf-8')


def generate_jwt():
    """Generate a JWT token for Zoom SDK authentication."""
    # Header
    header = {"alg": "HS256", "typ": "JWT"}
    
    # Payload - expires year 2100
    iat = int(time.time())
    exp = 4102444800  # January 1, 2100
    payload = {
        "appKey": SDK_KEY,
        "iat": iat,
        "exp": exp,
        "tokenExp": exp
    }
    
    # Encode
    encoded_header = base64url_encode(json.dumps(header, separators=(',', ':')))
    encoded_payload = base64url_encode(json.dumps(payload, separators=(',', ':')))
    
    # Sign
    signature_input = f"{encoded_header}.{encoded_payload}"
    signature = hmac.new(
        SDK_SECRET.encode('utf-8'),
        signature_input.encode('utf-8'),
        hashlib.sha256
    ).digest()
    encoded_signature = base64url_encode(signature)
    
    return f"{encoded_header}.{encoded_payload}.{encoded_signature}"


if __name__ == "__main__":
    jwt = generate_jwt()
    print("=" * 70)
    print("ZOOM SDK JWT TOKEN (valid until year 2100)")
    print("=" * 70)
    print()
    print(jwt)
    print()
    print("=" * 70)
    print()
    print("Next steps:")
    print("  1. Copy the JWT token above")
    print("  2. Paste it into app/src/main/assets/device_config.json")
    print("     under zoom.jwt_token")
    print("  3. Or add it to your .env file as ZOOM_JWT_TOKEN")

