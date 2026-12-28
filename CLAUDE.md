# CLAUDE.md – JLife

Kho này có 3 phần:

| Thư mục | Là gì | Phát hành ở đâu |
|---|---|---|
| `nguon/jlife-src.enc` + `.github/workflows/build-windows.yml` | App máy tính JLife (Electron), nguồn đã mã hoá (secret `SRC_KEY`) | GitHub Actions build bản Setup lên Releases khi file `.enc` đổi trên `main` |
| `android/` + `.github/workflows/build-android.yml` | App Android JLife (mở bản web toàn màn hình), xem `android/README.md` | File APK đã ký ở `web/tai/`, nút "Tải cho Android" trên jlifevn.com |
| `web/` | Web giới thiệu JLife (HTML tĩnh) | Hostinger Web Hosting, tên miền **https://jlifevn.com** |

Không bao giờ đưa key bí mật (Supabase service_role, payOS, Gmail, `SRC_KEY`...) vào `web/` hoặc vào Git. Ngoại lệ duy nhất: khoá **anon** công khai của Supabase trong `web/index.html` (giống app, ai cũng xem được, quyền do Edge Function kiểm soát).

## Web giới thiệu (`web/`)

- Công nghệ: 1 file `index.html` + `img/` + `favicon.ico` + `.htaccess`. Không có framework, không có bước build, không cần Node.js hay database.
- Giao diện "mẫu H – Cực quang lá xanh" (Gia Bảo chọn 12/12/2026), slogan **"Sống trọn, sống gọn"**, chữ tiêu đề Be Vietnam Pro.
- Nút "Tài khoản" mở hộp Đăng nhập/Đăng ký dùng chung tài khoản app: gọi Edge Function `account` (register `verify:true`, verify_email, resend_code, login, me, start_trial, create_payment → `checkoutUrl` payOS). Phiên lưu `localStorage` key `jlife-web-session`. Dùng thử Pro 3 ngày.
- "Build" = chính thư mục `web/`. Kiểm tra cục bộ: `cd web && python3 -m http.server 8765` rồi mở `http://localhost:8765/`, xem không có file 404 hay lỗi JS (Playwright).
- `.htaccess`: UTF-8, ép HTTPS, bỏ `www.`, trang không tồn tại trả về `index.html`, cache ảnh 7 ngày.
- Phần `<head>` phải toàn ký tự ASCII (chữ Việt viết dạng `&#7843;`…) để link preview (Facebook, Beacons) không lỗi bảng mã.
- `canonical`, `og:url`, `og:image`, `twitter:image` dùng URL tuyệt đối `https://jlifevn.com/...`.
- Ảnh minh hoạ dùng dữ liệu mẫu (người dùng "Minh Anh"), không dùng lịch/tên thật của Gia Bảo. Không dùng font có chân (serif).

## Đích deploy trên Hostinger

- Gói: Premium Web Hosting (order `1010542954`).
- Website: `jlifevn.com`, tài khoản hosting `u888719912`, thư mục `public_html`.
- SSL: chứng chỉ lifetime của Hostinger, đã bật chuyển hướng HTTPS. CDN Hostinger bật.
- Tên miền `jlifevn.com` đăng ký trên Hostinger (miễn phí năm đầu, hết hạn 12/12/2027).
- Bản cũ trên Cloudflare Workers: `https://jlife.jlifevn.workers.dev/` (Gia Bảo tự quản lý).
- Không lưu mật khẩu, API token hay khoá upload trong file này.

## Quy trình: "sửa nội dung X rồi cập nhật lên Hostinger"

1. Sửa file trong `web/` (thường là `web/index.html`). Giữ các quy tắc ở trên.
2. Kiểm tra cục bộ như mục trên, chụp ảnh demo gửi Gia Bảo duyệt (quy tắc dự án: xem trước rồi mới phát hành).
3. Khi Gia Bảo đồng ý, đóng gói: `cd web && zip -qr /tmp/jlife-web.zip .` (zip phải chứa cả `.htaccess`).
   - **QUAN TRỌNG: `public_html/app/` là web app JLife** (phục vụ ở `app.jlifevn.com`, gói đã dùng hết 3 website nên app nằm trong thư mục con). Deploy archive ghi đè TOÀN BỘ `public_html` và sẽ xoá `app/`. Vì vậy:
     - Cách an toàn nhất: chỉ tải lên các file đã đổi bằng `hosting_files_upload` (`overwrite: true`, tối đa 8 file / 5 MB mỗi lần), không dùng deploy archive.
     - Nếu buộc phải deploy archive: đưa bản build web app vào zip ở thư mục `app/` (bản build mới nhất: `jlife/ban-xem-truoc/ban-web/jlife-web-dist.zip` trong Project Files, hỏi thread web app nếu đã có bản mới hơn), rồi kiểm tra `https://app.jlifevn.com/` vẫn chạy sau khi deploy.
4. Qua Hostinger Connector:
   - `hosting_files_generate-upload-url` với `username=u888719912`, `domain=jlifevn.com` → nhận `url`, `auth_key`, `rest_auth_key` (không in ra, không lưu).
   - Tải zip lên: `scripts/hostinger-tus-upload.sh <url> <auth_key> <rest_auth_key> /tmp/jlife-web.zip jlife-web.zip` (cần POST 201, PATCH 204).
   - `hosting_websites_deploy-static-site-archive` với `archive_path=jlife-web.zip` (ghi đè toàn bộ `public_html`), rồi đợi `hosting_jobs_status` = `succeeded`.
5. Kiểm tra thật: `https://jlifevn.com/` trả 200, `https://www.jlifevn.com/` chuyển về 301, ảnh `img/og-image.jpg` 200, Playwright không có lỗi tài nguyên.
6. Commit thay đổi `web/` lên nhánh làm việc và mở PR.

Mạng của phiên cloud phải cho phép `srv1712-files.hstgr.io`, `jlifevn.com`, `www.jlifevn.com` (đã thêm vào môi trường Default). Nếu Hostinger đổi máy chủ file (`url` khác `srv1712-files`), cần xin cho phép host mới.

## An toàn

- Không tự mua tên miền, nâng/gia hạn gói, xoá website hay sửa DNS khi Gia Bảo chưa đồng ý rõ ràng.
- Mỗi lần deploy ghi đè cả trang: luôn hỏi trước khi đẩy lên.
