# J1IT — Lucky Wheel Food & Hangout Picker (Kotlin + Rust)

Ứng dụng Android giúp chọn quán ăn / quán nước ngẫu nhiên từ Google Sheet bằng vòng quay may mắn, tích hợp:
- **Tự động nhập Google Sheet** (đọc cả tên quán, món ăn, địa chỉ, link review TikTok, đánh giá, trạng thái).
- **Lọc thông minh** theo Quán ăn / Quán nước / Chưa đi và khoảng cách tới vị trí GPS hiện tại.
- **Vòng quay may mắn** (Pop-up **ĂN / KHÔNG ĂN**, hiệu ứng chúc mừng/thất vọng, mở Google Maps chỉ đường và mở link review).
- **Đăng nhập Google & Sao lưu lên Google Drive Cloud**.

## Cấu trúc dự án
- `rust_core/`: Lõi Rust (SQLite offline, RFC 4180 CSV parser, tính khoảng cách Haversine, UniFFI bindings).
- `android_app/`: Ứng dụng Android Kotlin + Jetpack Compose.
- `backend_api/`: Backend Rust (`axum`) tùy chọn.
