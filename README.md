# Paden Portal

A kiosk-style Android app for connecting to Wi-Fi and initiating Zoom calls.

## Features

- **Connect Screen**: Scan Wi-Fi QR codes or connect manually
- **Ready Screen**: Pulsing "BEGIN TRANSMISSION" button
- **Call Screen**: Full-screen video with custom controls (Mute, Camera, End Call)
- **Custom Zoom UI**: No default Zoom interface visible

## Quick Start

### 1. Clone and Setup Environment

```bash
# Clone the repository
git clone https://github.com/yourusername/PadenPortal.git
cd PadenPortal

# Copy environment files
cp .env.sample .env
cp secrets.properties.sample secrets.properties
cp app/src/main/assets/device_config.sample.json app/src/main/assets/device_config.json
```

### 2. Configure Your Credentials

#### Get Zoom SDK Credentials

1. Go to [Zoom App Marketplace](https://marketplace.zoom.us/)
2. Click **Develop** → **Build App**
3. Create a **Meeting SDK** app
4. Copy your **SDK Key** and **SDK Secret**

#### Edit `.env` file

```bash
# Zoom SDK credentials (for JWT generation)
ZOOM_SDK_KEY=your_actual_sdk_key
ZOOM_SDK_SECRET=your_actual_sdk_secret

# Zoom meeting details
ZOOM_MEETING_ID=your_meeting_id
ZOOM_MEETING_PASSWORD=your_meeting_password
ZOOM_DISPLAY_NAME=Your Display Name

# Wi-Fi (for QR code generation)
WIFI_SSID=YourNetworkName
WIFI_PASSWORD=YourNetworkPassword
WIFI_TYPE=WPA
```

#### Edit `secrets.properties` (for Android build)

```properties
ZOOM_MEETING_ID=your_meeting_id
ZOOM_MEETING_PASSWORD=your_meeting_password
ZOOM_DISPLAY_NAME=Your Display Name
```

### 3. Generate JWT Token

```bash
# Install Python dependencies
pip install python-dotenv

# Generate JWT token
cd scripts
python generate_jwt.py
```

Copy the generated JWT token.

### 4. Configure Device

Edit `app/src/main/assets/device_config.json`:

```json
{
  "zoom": {
    "jwt_token": "PASTE_YOUR_GENERATED_JWT_TOKEN_HERE",
    "meeting_id": "your_meeting_id",
    "password": "your_meeting_password",
    "display_name": "Your Display Name"
  },
  "app": {
    "device_name": "Paden Portal Device",
    "auto_join_on_ready": false
  }
}
```

### 5. Add Zoom SDK

1. Download the Zoom Meeting SDK for Android from [Zoom SDK Documentation](https://developers.zoom.us/docs/meeting-sdk/android/)
2. Extract the SDK files
3. Copy `mobilertc.aar` to `app/libs/`
4. Copy `commonlib.aar` to `app/libs/` (if included)

### 6. Build and Run

```bash
# Debug build
./gradlew assembleDebug

# Install to connected device
./gradlew installDebug
```

## Project Structure

```
PadenPortal/
├── .env.sample                    # Environment template (copy to .env)
├── secrets.properties.sample      # Gradle secrets template
├── app/
│   ├── src/main/
│   │   ├── java/com/padentech/padenportal/
│   │   │   ├── MainActivity.kt
│   │   │   ├── PadenPortalApp.kt
│   │   │   ├── config/
│   │   │   │   └── DeviceConfig.kt
│   │   │   ├── ui/
│   │   │   │   ├── ConnectFragment.kt
│   │   │   │   ├── ReadyFragment.kt
│   │   │   │   ├── QrScannerActivity.kt
│   │   │   │   └── ZoomMeetingActivity.kt
│   │   │   ├── util/
│   │   │   │   ├── NetworkUtils.kt
│   │   │   │   ├── SoundManager.kt
│   │   │   │   └── WifiQrParser.kt
│   │   │   └── zoom/
│   │   │       └── ZoomHelper.kt
│   │   ├── assets/
│   │   │   ├── device_config.sample.json  # Config template
│   │   │   └── device_config.json         # Your config (gitignored)
│   │   └── res/
│   └── libs/                              # Place Zoom SDK AAR files here
└── scripts/
    ├── generate_jwt.py                    # JWT token generator
    └── gen-qr-code.py                     # Wi-Fi QR code generator
```

## Scripts

### Generate JWT Token

```bash
cd scripts
pip install python-dotenv
python generate_jwt.py
```

This generates a long-lived JWT token (valid until 2100) for Zoom SDK authentication.

### Generate Wi-Fi QR Code

```bash
cd scripts
pip install python-dotenv qrcode[pil]
python gen-qr-code.py
```

This creates `wifi_qr.png` that can be scanned to connect to your Wi-Fi network.

## Environment Variables

| Variable | Description | Used By |
|----------|-------------|---------|
| `ZOOM_SDK_KEY` | Zoom Meeting SDK Key | `generate_jwt.py` |
| `ZOOM_SDK_SECRET` | Zoom Meeting SDK Secret | `generate_jwt.py` |
| `ZOOM_MEETING_ID` | Default meeting ID | `secrets.properties`, `device_config.json` |
| `ZOOM_MEETING_PASSWORD` | Default meeting password | `secrets.properties`, `device_config.json` |
| `ZOOM_DISPLAY_NAME` | Display name in meetings | `secrets.properties`, `device_config.json` |
| `ZOOM_JWT_TOKEN` | Generated JWT token | `device_config.json` |
| `WIFI_SSID` | Wi-Fi network name | `gen-qr-code.py` |
| `WIFI_PASSWORD` | Wi-Fi password | `gen-qr-code.py` |
| `WIFI_TYPE` | Wi-Fi security type (WPA/WEP) | `gen-qr-code.py` |

## Configuration Files

### `.env` (gitignored)

Master environment file for all secrets. Used by Python scripts.

### `secrets.properties` (gitignored)

Gradle properties file for Android build configuration.

### `device_config.json` (gitignored)

Runtime configuration for the Android app. Contains meeting credentials and JWT token.

## Screens

### Connect Screen
- Scan Wi-Fi QR code button
- Manual Wi-Fi settings button
- Connection status indicator
- Continue button (appears when connected)

### Ready Screen
- Large pulsing "BEGIN TRANSMISSION" button
- Connection status
- Back button to Connect screen

### Call Screen (Zoom Meeting)
- Full-screen video view
- Mute toggle button
- Camera toggle button
- End call button
- Minimal status display

## Wi-Fi QR Code Format

The app supports the standard Wi-Fi QR code format:

```
WIFI:S:<SSID>;T:<WPA|WEP|blank>;P:<PASSWORD>;H:<true|false>;;
```

Example:
```
WIFI:S:MyNetwork;T:WPA;P:mypassword123;;
```

## Kiosk Mode

The app is designed for kiosk mode. To enable:

1. Set as Device Owner app
2. Use Android's Lock Task mode
3. Disable system navigation
4. Configure auto-start on boot

## Troubleshooting

### Zoom SDK Issues
- Ensure `mobilertc.aar` is in `app/libs/`
- Check SDK version compatibility with your Android version
- Verify JWT token is valid and not expired

### JWT Token Issues
- Make sure `ZOOM_SDK_KEY` and `ZOOM_SDK_SECRET` are correct
- Regenerate the token if authentication fails
- Check that the token is properly copied to `device_config.json`

### Camera/QR Issues
- Grant camera permission when prompted
- Ensure adequate lighting for QR scanning
- Check that QR code follows Wi-Fi format

### Network Issues
- Check Wi-Fi is enabled
- Verify internet connectivity
- For QR codes, the app opens system Wi-Fi settings for connection

## Security Notes

⚠️ **Never commit secrets to version control!**

The following files contain sensitive information and are gitignored:
- `.env` - All environment variables
- `secrets.properties` - Gradle build secrets
- `app/src/main/assets/device_config.json` - Runtime configuration

If you accidentally commit secrets:
1. Immediately rotate your Zoom SDK credentials
2. Generate a new JWT token
3. Change your Wi-Fi password
4. Consider using [git-filter-repo](https://github.com/newren/git-filter-repo) to remove from history

## License

MIT License - See [LICENSE](LICENSE) file for details.
