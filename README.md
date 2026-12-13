# Phone Manager 0.1 · Bản thử nghiệm
[Tải APK cho cả hai máy](https://github.com/lehuunghi/Phone-manager/raw/refs/heads/main/PhoneManager.apk)

Android 9+, không cần root. Chỉ dùng trên hai thiết bị của bạn. Chưa thử trên máy thật. APK ký bằng khóa thử nghiệm tạm thời, bản sau có thể phải gỡ bản cũ. SHA-256
```
ec177ae179a80c6362b7e5ff1007c7982d157364debb44e0c0e239ade17e0a60
```

## VPS Linux dùng systemd + aaPanel
Cần Python 3.8+, OpenSSL, git, quyền quản trị và cổng nội bộ 8765 còn trống. Dùng một tên miền con riêng trỏ về IP công cộng. Nếu VPS sau router, chuyển tiếp HTTPS 443 đến máy chạy aaPanel, không công khai cổng quản trị hoặc 8765.

Trong Terminal của aaPanel với quyền root, chạy
```sh
git clone https://github.com/lehuunghi/Phone-manager.git
cd Phone-manager
python3 -B test.py
bash install.sh
cat /etc/phone-manager.key
```
Giữ kín chuỗi 64 ký tự. Chỉ nhập vào hai máy. Không gửi qua chat hoặc đưa lên GitHub. Script tạo dịch vụ phone-manager, đọc lại khóa cũ khi cài lại. Để đổi khóa, chạy `openssl rand -hex 32 > /etc/phone-manager.key` với quyền root sau lần cài đầu, chạy lại script và cập nhật cả hai máy.

1. Trong Website tạo site riêng như sim.example.com. Bật SSL với chứng chỉ hợp lệ và bắt buộc HTTPS.
2. Trong Reverse Proxy chuyển toàn bộ đường dẫn / sang http://127.0.0.1:8765, giữ nguyên đường dẫn và header Authorization, cho phép GET, POST, DELETE. Tắt cache, ghi nội dung request và quy tắc đổi đường dẫn. Không cần Cloudflare. Không đặt trang đăng nhập aaPanel tại tên miền này.
3. Thử `curl -i https://sim.example.com/A` (thay tên miền thật). Kết quả mong đợi là 403 vì chưa truyền khóa. Nếu 502, xem `systemctl status phone-manager` và cấu hình proxy. Trang chủ / trả 404 theo thiết kế.

## Sử dụng
- Cài cùng APK. Redmi chọn A và Server. POCO chọn B và Client. Muốn xem lẫn nhau chọn Hybrid trên cả hai, vẫn giữ A và B khác nhau.
- Nhập URL gốc HTTPS không kèm đường dẫn và cùng khóa trên cả hai. Không dùng địa chỉ quản trị aaPanel. Đồng bộ giờ tự động. Khóa chỉ nằm trong phiên app, có thể phải nhập lại khi xoay màn hình hoặc mở lại.
- Trên máy chia sẻ chọn Hai SIM trước, bấm Bắt đầu phiên, cấp quyền và bấm lại. Bắt đầu phiên ở Client. Kiểm tra nhà mạng và trạng thái hai khe, không hiển thị số thuê bao. Đang bật không đảm bảo có sóng.
- Dừng phiên để thay đổi mục. Danh bạ lấy tối đa 100 dòng số theo tên, SMS và lịch sử lấy 100 bản ghi gần nhất mỗi loại. Nội dung mỗi SMS tối đa 1200 ký tự, có thể chứa OTP. Không phân loại SMS và lịch sử theo SIM ở bản này. Android hoặc trình cài có thể chặn quyền SMS/nhật ký. Nếu không cấp được hãy bỏ chọn mục bị chặn.
- Phiên chạy khi màn hình app mở, cập nhật sau mỗi lượt khoảng 12 giây. Rời app hoặc khóa màn hình sẽ dừng khi Activity bị ẩn. Không tự chạy nền. Khi mất kết nối hãy kiểm tra mốc giờ trên dữ liệu.
- Gửi tại máy mở trình SMS hệ thống. Chuyển bản nháp sang máy kia chỉ giữ một bản trong 45 giây. Mở phiên Server/Hybrid ở máy nhận, duyệt số và nội dung, chọn SIM trong trình SMS nếu được hỗ trợ rồi tự bấm Gửi. Mở trình SMS sẽ dừng phiên chia sẻ. Không có xác nhận SMS đã gửi, tránh gửi trùng. Không hỗ trợ gọi hoặc gửi SMS tự động.
- Cả hai máy có khóa đều được tin cậy. Dùng HTTPS và AES-256-GCM, khóa dữ liệu và mã xác thực được dẫn xuất riêng từ khóa ngẫu nhiên. Dịch vụ chỉ lưu bản mã mới nhất mỗi luồng trong RAM khoảng 45 giây. VPS tạo và giữ khóa gốc khi cài, cần bảo vệ quyền root. Máy chủ có thể thấy IP và thời điểm kết nối. Không chia sẻ khóa với thiết bị khác.

## Build
Cần JDK 17, Android SDK platform 35, Build Tools 35.0.0 và zip. Đặt ANDROID_HOME, KEYSTORE trỏ đến keystore riêng và KS_PASS là mật khẩu keystore cũng dùng cho khóa ký. Chạy `bash build.sh`. Có thể dùng ECJ qua biến ECJ trỏ đến ecj-3.39.0.jar. Script ghi đè APK cục bộ.
