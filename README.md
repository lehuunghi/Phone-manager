# Phone Manager 0.5 · Bản thử nghiệm
[Tải APK cho cả hai máy](https://github.com/lehuunghi/Phone-manager/raw/refs/heads/main/PhoneManager.apk)

Android 9+, không cần root. Chỉ dùng trên hai thiết bị của bạn. Chưa thử trên máy thật. APK ký bằng khóa thử nghiệm tạm thời, bản sau có thể phải gỡ bản cũ. SHA-256
```
f58eba92407dea7cc8b8f1f5f0b2839149b2b7ebfe8d699bc833ab706093f675
```

## Khôi phục kết nối trong 0.5
Cập nhật APK cả hai máy. VPS 0.2 trở lên giữ nguyên. Phiên đang hoạt động tự thử đồng bộ lại sau lỗi với thời gian chờ 2, 4, 8, 16 rồi 30 giây, tính từ khi lượt trước kết thúc. Khi thành công trở về 12 giây. Dịch vụ SIM chạy nền cũng thử khi Android báo mạng mặc định mới. Đây là các lượt HTTPS riêng. Android có thể trì hoãn hoặc dừng dịch vụ. Khi bị dừng, mở app và bắt đầu phiên lại. Không tự gửi lại SMS, không tự khôi phục quyền nhận bản nháp của phiên đã dừng.

## Khóa và yêu cầu SMS trong 0.4
Cài 0.5 trên cả hai thiết bị. Cần đặt PIN, hình vẽ hoặc mật khẩu màn hình Android. Bấm Mở khóa để xác thực. Khóa ngay hoặc đưa ứng dụng ra nền để khóa khi màn hình ứng dụng bị ẩn. Phiên nền đã bật vẫn có thể chia sẻ trạng thái SIM. Khóa áp dụng cả ba chế độ.

1. Trên Redmi chọn Server, bật Nhận yêu cầu SMS từ máy ghép đôi trước khi bắt đầu phiên. Mặc định tắt. Dừng phiên để thu hồi. Mỗi phiên dùng mã riêng để bỏ qua bản nháp của phiên trước.
2. POCO chọn Client, kết nối và chờ trạng thái cho phép. Nhập số và nội dung rồi chọn Yêu cầu máy kia gửi bằng SIM của máy đó. Nút gửi trực tiếp dùng SIM của máy đang cầm.
3. Trong 45 giây, mở khóa app Redmi, kiểm tra bản nháp, chọn SIM và xác nhận gửi. Nếu không ai duyệt, tin không tự gửi. Giữ hai phiên mở để POCO nhận cập nhật. Trạng thái Android nhận yêu cầu không chứng minh SMS đã phát. Không có trạng thái gửi khi dùng ứng dụng SMS ngoài.
4. Chỉ dùng giữa hai máy tin cậy. Quyền áp dụng cho thiết bị giữ khóa chung, không xác thực danh tính phần cứng. Nếu lộ khóa hãy đổi khóa trên VPS.

## VPS Linux dùng systemd + aaPanel
Cần Python 3.8+, OpenSSL, git, quyền quản trị và cổng nội bộ 8765 còn trống. Dùng một tên miền con riêng trỏ về IP công cộng. Nếu VPS sau router, chuyển tiếp HTTPS 443 đến máy chạy aaPanel, không công khai cổng quản trị hoặc 8765.

Trong Terminal của aaPanel với quyền root, chạy
```sh
git clone https://github.com/lehuunghi/Phone-manager.git
cd Phone-manager
python3 -B test.py
bash install.sh
```
Nếu đã cài 0.1, vào thư mục Phone-manager và chạy `git pull --ff-only`, `python3 -B test.py` rồi `bash install.sh`. Dịch vụ sẽ khởi động lại, giữ khóa hiện tại. Cài APK 0.5 trên cả hai máy.

1. Trong Website tạo site riêng như sim.example.com. Bật SSL với chứng chỉ hợp lệ và bắt buộc HTTPS.
2. Trong Reverse Proxy chuyển toàn bộ đường dẫn / sang http://127.0.0.1:8765, giữ nguyên đường dẫn và header Authorization, cho phép GET, POST, DELETE. Tắt cache, ghi nội dung request và quy tắc đổi đường dẫn. Không cần Cloudflare. Không đặt trang đăng nhập aaPanel tại tên miền này.
3. Thử `curl -i https://sim.example.com/A` (thay tên miền thật). Kết quả mong đợi là 403 vì chưa truyền khóa. Nếu 502, xem `systemctl status phone-manager` và cấu hình proxy. Trang chủ / trả 404 theo thiết kế.

## Thiết lập quyền lần đầu
Nếu đang dùng 0.2 đến 0.4 chỉ cần cập nhật APK, VPS giữ nguyên. Mở app, chọn các quyền cần dùng trên từng máy, bấm Xin quyền đã chọn rồi duyệt từng hộp thoại Android. Máy chỉ xem có thể bỏ qua. Mở lại bằng Kiểm tra và cấp quyền. Mục Cài đặt dẫn đến trang thông tin ứng dụng. Cấp quyền không tự bật phiên chia sẻ.

## Ghép đôi
1. Từ thư mục dự án trong Terminal aaPanel chạy `bash pair.sh` bằng root. Mã chỉ dùng cho một máy, có hiệu lực 120 giây, tối đa 5 lần thử. Tạo mã mới sẽ hủy mã chưa dùng.
2. Redmi chọn A, Server. Nhập URL HTTPS gốc và mã 6 số, bấm Ghép đôi. Lặp lại với mã mới cho POCO, chọn B, Client. Hybrid cho phép xem lẫn nhau. Bật giờ tự động.
3. Android lưu khóa đã mã hóa bằng Android Keystore. VPS có khóa gốc, chỉ dùng VPS tin cậy. Không ghi nội dung request/response của /pair vào log. Quên máy chủ chỉ xóa ghép nối cục bộ. Nếu mất máy, đổi khóa bằng `openssl rand -hex 32 > /etc/phone-manager.key` sau lần cài đầu, chạy lại `bash install.sh` rồi ghép lại từng máy.

## Sử dụng
- Server hoặc Hybrid chọn Hai SIM, bật Chạy nền, bấm Bắt đầu phiên. Cho phép thông báo và quyền điện thoại rồi bấm lại nếu cần. Client mở phiên để xem. Chạm thông báo để trở lại hoặc Dừng để kết thúc. Nền chỉ cập nhật SIM và kiểm tra bản nháp khoảng 12 giây mỗi lượt. Android có thể ngắt dịch vụ, không tự khởi động lại. Android 15+ giới hạn dataSync khi chạy nền. Xem https://developer.android.com/develop/background-work/services/fgs/timeout
- Muốn xem danh bạ, SMS hoặc nhật ký, dừng phiên, tắt Chạy nền, chọn từng mục và giữ app mở. Giới hạn 100 dòng mỗi mục, 1200 ký tự mỗi SMS. Nội dung có thể chứa OTP. Android có thể chặn quyền đọc. Dữ liệu mới nhất trên VPS hết hạn sau khoảng 45 giây. Bật SIM không đồng nghĩa có sóng.
- Gửi trực tiếp dùng SIM trên máy đang thao tác. Cấp quyền SMS và điện thoại, bấm lại, chọn SIM, kiểm tra số, nội dung và số phần tính phí rồi xác nhận. Nếu quyền bị chặn, mở ứng dụng SMS hệ thống. Không có xác nhận phát thành công.
- Từ Client chuyển bản nháp sang máy kia. Máy Server cần mở phiên, duyệt bản nháp và xác nhận gửi trên máy đó. Bản nháp mới nhất tồn tại khoảng 45 giây kể cả sau khi gửi, tránh gửi trùng. Không hỗ trợ gửi tự động từ xa.
- Dữ liệu qua HTTPS và AES-256-GCM. Hai máy chia sẻ cùng khóa, đều có thể đọc nội dung đã chia sẻ. VPS lưu bản mã tạm trong RAM, có thể thấy IP và thời điểm kết nối.

## Build
Cần JDK 17, Android SDK platform 35, Build Tools 35.0.0 và zip. Đặt ANDROID_HOME, KEYSTORE trỏ đến keystore riêng và KS_PASS là mật khẩu keystore cũng dùng cho khóa ký. Chạy `bash build.sh`. Có thể dùng ECJ qua biến ECJ trỏ đến ecj-3.39.0.jar. Script ghi đè APK cục bộ.
