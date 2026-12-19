# Bàn phím Việt (Android IME)

Bàn phím thay thế bàn phím mặc định, tách ra từ app YouTube lite: giao diện tối, phím vàng khi bấm, gõ tiếng Việt Telex.

## Build trên GitHub
1. Tạo repo mới, upload TOÀN BỘ nội dung thư mục này (nhớ cả thư mục `.github`).
2. Vào tab **Actions** -> workflow **Build APK** -> chạy (hoặc tự chạy khi push).
3. Tải `BanPhimViet.apk` ở mục **Releases** (hoặc Artifacts).

## Cài và dùng
1. Cài APK, mở app "Bàn phím Việt".
2. Bấm nút 1 -> bật công tắc "Bàn phím Việt". Bấm nút 2 -> chọn "Bàn phím Việt".
3. Chạm vào ô nhập chữ ở bất kỳ app nào là dùng được.

## Tính năng
- Chạm đa điểm, phím chỉ sáng vàng khi đang chạm (không còn con trỏ vàng kẹt một phím).
- Telex: aa=â ee=ê oo=ô dd=đ aw=ă ow=ơ uw=ư; s f r x j = sắc huyền hỏi ngã nặng; z xóa dấu. Hỗ trợ chữ HOA (nút ⇧, bấm đúp = Caps Lock).
- Nút "Telex: Bật/Tắt" ngay trên bàn phím. Tự tắt Telex ở ô mật khẩu, email, URL.
- Trang ký hiệu `?123`, nút "Hết" xóa toàn bộ ô nhập, giữ phím xóa để xóa liên tục.
- Nút Enter đổi theo ô nhập: Tìm / Đi / Gửi / Tiếp / Xong.
- Tùy chọn (trong app): điều khiển bằng phím mũi tên + OK cho remote/TV box. Mặc định TẮT; khi bật, con trỏ vàng chỉ hiện sau khi bấm phím mũi tên và biến mất khi chạm màn hình.

## Nếu build lỗi minSdk
`app/build.gradle` đang để `minSdk 14` (cho máy cũ như Galaxy Tab P7500). Nếu Gradle báo lỗi về minSdk, đổi thành `minSdk 21`.
