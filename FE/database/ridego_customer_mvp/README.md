# RideGo - Database cho Customer MVP

**Stack:** Android (Kotlin + Jetpack Compose), NestJS (TypeScript), PostgreSQL 16+.

## 1. Scope

Bản hiện tại CHỈ tập trung vào khách hàng: đăng ký/đăng nhập, xem danh sách xe, tìm xe trống theo thời gian, đặt xe, thanh toán online, lịch sử đơn, báo cáo tình trạng lúc nhận/trả xe và đánh giá sau thuê.

**Tạm loại bỏ:** `maintenance_records`, `refunds`, mọi role `staff`/`admin`, `recorded_by` của nhân viên. Chưa thu và hoàn tiền cọc; giá đơn chỉ gồm phí thuê. Thanh toán tiền thật cần quy trình xử lý sự cố/hoàn tiền trước khi triển khai production.

## 2. Chín bảng

| Bảng | Chức năng | Quan hệ chính |
|---|---|---|
| `users` | Khách hàng, email, mật khẩu đã băm, trạng thái tài khoản | `1 users -> N bookings` |
| `stations` | Trạm nhận/trả, địa chỉ, vị trí | `1 stations -> N vehicles, N bookings` |
| `vehicle_models` | Mẫu xe, hãng, giá giờ/ngày | `1 vehicle_models -> N vehicles, N images` |
| `vehicles` | Từng xe vật lý, biển số, vị trí | `1 vehicles -> N bookings` |
| `vehicle_model_images` | URL hình ảnh mẫu xe | `N images -> 1 vehicle_models` |
| `bookings` | Khoảng thuê, giá snapshot, trạng thái | `N bookings -> 1 users, 1 vehicles, 1 stations` |
| `payments` | Các lần thử thanh toán online | `N payments -> 1 bookings` |
| `handover_reports` | Báo cáo do khách tự nhập lúc nhận/trả | Tối đa 2/booking theo `stage` |
| `reviews` | Đánh giá sau khi thuê | Tối đa 1/booking |

Chi tiết cột, FK, CHECK và index nằm ở `schema.sql`. ERD ở `ERD.mmd`.

## 3. Thiết kế nghiệp vụ chính

1. **Tách `vehicle_models` / `vehicles`:** Honda Vision là mẫu; mỗi biển số là một chiếc xe với lịch thuê riêng.
2. **Không dùng `is_booked` đơn giản:** trạng thái đặt xe được tính từ `bookings` kết hợp khoảng thời gian. PostgreSQL `EXCLUDE USING gist` chặn hai booking trùng lịch cùng xe, kể cả request đồng thời.
3. **Giữ chỗ có hạn:** `pending_payment` giữ xe đến `payment_deadline`. Worker sẽ đổi thành `expired`; DB không tự hết hạn bằng đồng hồ.
4. **Giá snapshot:** `unit_rate_vnd`, `billable_units` và `total_fee_vnd` lưu ở `bookings`. Giá mẫu xe đổi sau đó không sửa lịch sử giao dịch.
5. **Giá dùng VND nguyên:** `BIGINT`; thời gian dùng `TIMESTAMPTZ` và thời gian hiển thị do client chuyển theo múi giờ.
6. **Nhận/trả cùng trạm:** `bookings.station_id`. Nếu cho phép trả trạm khác, cần thêm logic phân bổ xe ở các trạm và trường điểm trả riêng.
7. **Thanh toán:** demo dùng VNPay/MoMo. Một đơn có thể có nhiều lần thử nhưng tối đa một thanh toán thành công. Chỉ cập nhật `confirmed` sau khi server xác minh callback/webhook; không tin kết quả ứng dụng Android tự gửi. Nếu tiền về sau khi đơn hết hạn, không tự xác nhận vì slot có thể đã được cấp cho người khác.
8. **Nhận/trả:** `handover_reports` là ảnh/ghi chú do khách tự khai, không phải chứng cứ đã được nhân viên kiểm tra. NestJS phải kiểm tra quyền sở hữu, đúng giai đoạn và giới hạn dữ liệu tải lên.
9. **Đánh giá:** chỉ người đặt đơn đó mới được đánh giá và chỉ khi `completed`. Dùng `bookings.customer_id` thay vì lưu thừa `user_id` trong `reviews`.
10. **Tình trạng xe:** `vehicles.availability_status` chỉ quyết định xe có thể đưa vào danh sách thuê; xe đang được thuê hay không phải xem bảng `bookings`.
11. **Xe trả muộn:** kiểm tra `ongoing` dù đã qua `end_at`; để triển khai thực tế, cần thời gian đệm giữa lượt thuê, xử lý trả trễ và chính sách tranh chấp.
12. **Auth:** mật khẩu băm Argon2id/bcrypt, không lưu plaintext, kiểm tra chủ sở hữu ở từng endpoint; email xác thực/khóa tài khoản có thể phát triển dần.

## 4. Kịch bản đặt xe

1. Khách chọn trạm và khoảng thời gian.
2. Backend truy vấn xe còn trống (xem `queries.sql`).
3. Khách xác nhận xe; backend **tự tính lại tiền** rồi INSERT vào `bookings` trong transaction với `pending_payment` và deadline giữ chỗ.
4. Nếu 2 người chọn cùng xe cùng thời gian, PostgreSQL sẽ từ chối một INSERT vì constraint `ex_booking_no_overlapping_vehicle`; API trả lỗi 409 Conflict.
5. Tạo payment attempt và chuyển khách sang cổng thanh toán.
6. Backend kiểm tra webhook/giao dịch, idempotency, khớp số tiền; nếu booking chưa hết hạn mới cập nhật `payments.succeeded` + `bookings.confirmed` trong một transaction.
7. Khách xem lịch sử thuê; lúc nhận/trả có thể điền `handover_reports`.
8. Backend chuyển trạng thái tương ứng `ongoing` rồi `completed`; sau đó cho phép `reviews`.

**Lưu ý quan trọng:** Khi chưa tích hợp quy trình hoàn tiền, chỉ dùng thanh toán mô phỏng/sandbox. Không nên thu tiền thật vì vẫn có thể cần hoàn tiền khi đơn bị hủy, lỗi thanh toán muộn, tranh chấp hoặc xe không còn sẵn.

## 5. Chạy thử local

```bash
createdb ridego
psql -d ridego -f schema.sql
psql -d ridego -f seed.sql
```

`schema.sql` chạy trên database trống và yêu cầu quyền tạo extension `btree_gist`.

`queries.sql` là các truy vấn ví dụ có tham số `$1`, `$2`, `$3` để gắn vào NestJS repository. **Không** chạy nguyên file trực tiếp trong `psql`.

## 6. Đề xuất thứ tự học/triển khai

- **Phase 1:** `users` - Register, Login, JWT/Refresh Token, Profile.
- **Phase 2:** `stations`, `vehicle_models`, `vehicles`, `vehicle_model_images` - danh sách xe, lọc, xem chi tiết.
- **Phase 3:** `bookings` - kiểm tra lịch trống, tạo/hủy đơn, lịch sử đơn, giữ chỗ và timeout.
- **Phase 4:** `payments` - cổng sandbox, callback/webhook, idempotency.
- **Phase 5:** `handover_reports`, `reviews` - nhận/trả xe và đánh giá.

## 7. Mở rộng trong tương lai

Sau khi Customer MVP ổn định, có thể thêm bảng `staff`, role/permission, nhật ký kiểm tra, `maintenance_records`, `refunds`, deposits, lịch điều phối và quản lý đa trạm. Nên dùng migration để thay đổi schema thay vì sửa trực tiếp database đã có dữ liệu.
