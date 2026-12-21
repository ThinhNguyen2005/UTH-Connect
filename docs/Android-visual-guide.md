# Luyện mắt thiết kế Android qua UTH Connect

Hãy mở màn nhập tài khoản và tự hỏi **mắt mình dừng ở đâu trước, rồi tay mình sẽ chạm vào đâu?** Người dùng cần nhận ra mục đích của màn, tìm thấy ô nhập và biết cách đi tiếp. Nếu bạn nhớ đường sóng nhưng phải tìm nút, hãy chỉnh lại thứ tự thu hút ánh nhìn.

Đây là bài tập để áp dụng cho màn mới. Tra cứu giá trị và thành phần trong [Design System](Design-system.md), tiêu chí nghiệm thu trong [UI/UX](UI-UX.md).

## Dựng một màn đăng nhập theo từng lớp

1. **Bắt đầu bằng chữ và khoảng trống.** Căn tiêu đề, mô tả, trường nhập và nút theo cùng một mép. Đặt mô tả sát tiêu đề, chừa khoảng lớn hơn trước ô nhập. Thử bỏ các đường phân cách. Nếu vẫn nhận ra từng nhóm, khoảng cách đã làm đủ việc.
2. **Chọn điểm nhấn.** Dành mảng màu đặc dễ thấy cho hành động chính. Dùng cỡ và độ đậm để phân biệt tiêu đề với mô tả. Thu nhỏ ảnh chụp cho đến khi khó đọc chữ rồi xem còn nhận ra hành động chính hay không.
3. **Đưa màu ra mép.** Quan sát `AuthWave` trên và dưới màn hình. Mắt nối các hàng chấm thành đường cong khi chúng cùng hướng và nhạt dần về vùng đọc. Muốn sóng rõ hơn, thử tăng mật độ ở đỉnh sóng trước khi tăng độ đậm toàn nền. So lại ở nơi nhãn và chấm gần nhau nhất.
4. **Tạo chiều sâu có chọn lọc.** So sánh hai ô trên màn mật khẩu. Khi chuyển con trỏ, quan sát nền đổi từ `surface` sang `primaryContainer`. Nhãn và biểu tượng đổi màu để nhận biết ô đang nhập dù không có viền. Bóng 1dp của `authInputShadow()` giúp tách trường khỏi nền. Nút chính thu hút ánh nhìn bằng màu nền đặc. Giữ hiệu ứng sẵn có của nút và công tắc, để bộ chọn VI/EN phẳng. Tắt thử bóng để kiểm tra xem vẫn nhận ra trường đang nhập và trường có lỗi hay không.
5. **Thử khi đang bận.** Mở bàn phím, nhập sai rồi sửa. Nhịp trôi của sóng nên lắng xuống để người dùng theo dõi con trỏ. Dòng lỗi ở sát trường tương ứng, nút tiếp tục vẫn có thể cuộn tới.

## Đổi ngữ cảnh, giữ thứ tự ưu tiên

Ở **Trang chủ**, lưới chấm biến mất và sóng chỉ còn một lớp màu tĩnh rất nhạt. Kiểm tra xem mắt có chuyển ngay sang nội dung khi đăng nhập xong không. Với **lịch học**, giờ và tên môn cần đọc nhanh theo hàng. Thử đặt cả nhóm trên một bề mặt liền và dùng khoảng cách để phân hàng. Khi cả thẻ cần nổi lên khỏi nền, `UthCard` đã có bóng 6dp ở giao diện sáng và 4dp ở giao diện tối.

| Dấu hiệu khi xem lại | Thử sửa một yếu tố | Cách kiểm tra |
|---|---|---|
| Chấm trông như dấu tiếng Việt quanh tiêu đề | Giảm mật độ ở phía gần chữ | Đổi sang tiêu đề dài hai dòng và phóng lớn chữ |
| Ô mật khẩu trông như nút thứ hai | Giảm độ nổi của ô, giữ nhãn và màu nền khi nhận focus | Nhìn ảnh xám và chỉ ra đâu là nơi nhập, đâu là nơi gửi |
| Khối bóng dài ra khi báo lỗi | Giới hạn bóng vào thân trường | So hai ảnh trước và sau khi nhập sai |
| Chuyển bước có cảm giác mở lại ứng dụng | Giữ nền chung, chỉ chuyển nội dung cần thay | Quay chậm lúc tiến và quay lại, tìm khung hình lóe sáng |

## Bài tập tự đánh giá

Giữ cùng dữ liệu, kích thước và giao diện sáng hoặc tối. Chụp bản đầu, sửa **một** yếu tố rồi chụp lại. Ghi kết quả bằng một câu có thể kiểm chứng, chẳng hạn “Khi tăng cỡ chữ, dòng thứ hai của tiêu đề đã nằm ngoài dải chấm”. Lặp lại với giao diện còn lại, màn hẹp và chế độ tắt chuyển động. Dùng phép đo tương phản và TalkBack để kiểm tra những điều ảnh chụp không thể xác nhận.
