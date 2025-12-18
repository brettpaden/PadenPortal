#!/usr/bin/env python3
"""
Wi-Fi QR Code Generator
Generates a QR code that can be scanned to connect to a Wi-Fi network.

Usage:
    1. Copy ../.env.sample to ../.env and fill in your Wi-Fi credentials
    2. Run: python gen-qr-code.py
    3. The QR code will be saved as wifi_qr.png
"""

import os
import sys
from pathlib import Path

try:
    import qrcode
except ImportError:
    print("Error: qrcode library not installed. Run: pip install qrcode[pil]")
    sys.exit(1)

try:
    from dotenv import load_dotenv
except ImportError:
    print("Error: python-dotenv not installed. Run: pip install python-dotenv")
    sys.exit(1)

# Load environment variables from .env file in project root
env_path = Path(__file__).parent.parent / ".env"
load_dotenv(env_path)

# Get Wi-Fi credentials from environment
WIFI_SSID = os.getenv("WIFI_SSID")
WIFI_PASSWORD = os.getenv("WIFI_PASSWORD")
WIFI_TYPE = os.getenv("WIFI_TYPE", "WPA")  # Default to WPA

if not WIFI_SSID or not WIFI_PASSWORD:
    print("Error: WIFI_SSID and WIFI_PASSWORD must be set in .env file")
    print(f"Looking for .env at: {env_path}")
    print("\nCreate a .env file with:")
    print("  WIFI_SSID=YourNetworkName")
    print("  WIFI_PASSWORD=YourNetworkPassword")
    print("  WIFI_TYPE=WPA")
    sys.exit(1)

def generate_wifi_qr():
    """Generate a Wi-Fi QR code from environment variables."""
    wifi_string = f"WIFI:T:{WIFI_TYPE};S:{WIFI_SSID};P:{WIFI_PASSWORD};;"
    img = qrcode.make(wifi_string)
    
    output_path = Path(__file__).parent / "wifi_qr.png"
    img.save(output_path)
    print(f"Wi-Fi QR code generated: {output_path}")
    print(f"  SSID: {WIFI_SSID}")
    print(f"  Type: {WIFI_TYPE}")

if __name__ == "__main__":
    generate_wifi_qr()
