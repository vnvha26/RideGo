# RideGo - Database cho Customer MVP (v2)

**Stack:** Android (Kotlin + Jetpack Compose), NestJS (TypeScript), PostgreSQL 16+.

v2 giữ nguyên hướng thiết kế của v1 (tách mẫu xe / xe vật lý, EXCLUDE chống trùng lịch, giá snapshot), nhưng chuyển các quy tắc quan trọng từ "backend nhớ kiểm tra" xuống **DB tự chặn**, và bổ sung các bảng còn thiếu cho auth và thanh toán.

## 1. Scope

Chỉ khách hàng: đăng ký/đăng nhập, xem xe, tìm xe trống theo thời gian, đặt xe, thanh toán online (VNPay/MoMo sandbox), lịch sử đơn, tự báo cáo lúc nhận/trả, đánh giá.

**Chưa có:** staff/admin, bảo dưỡng, tiền cọc, hoàn tiền tự động. Vì chưa có hoàn tiền: **chỉ cho hủy đơn chưa thanh toán** và chỉ dùng cổng sandbox.

## 2. Mười bảng

| Bảng | Chức năng | Mới / đổi ở v2 |
|---|---|---|
| `users` | Tài khoản khách | + `deleted` (soft delete), `deleted_at`, `last_login_at`, CHECK định dạng email/phone |
| `stations` | Trạm nhận/trả | + `open_time`, `close_time`, `phone` |
| `vehicle_models` | Mẫu xe, giá giờ/ngày | + UNIQUE (brand, model_name) |
| `vehicles` | Từng xe vật lý | + trạng thái `retired` |
| `vehicle_images` | Ảnh thật của **từng xe** (đúng màu, đúng biển số) | **Thay** `vehicle_model_images`; UNIQUE thứ tự ảnh `DEFERRABLE` |
| `bookings` | Đơn thuê | + `buffer_minutes`, `blocked_until`, `confirmed_at`, `cancel_reason`; trigger + CHECK trạng thái |
| `payments` | Các lần thử thanh toán | + `refund_required`, mã phản hồi, lý do lỗi; trigger khớp số tiền |
| `payment_events` | Log IPN/webhook thô + idempotency | **Mới** |
| `handover_reports` | Khách tự báo cáo nhận/trả, **1–1 với `bookings`** (1 dòng: cột `pickup_*` + `return_*`) | INSERT lúc nhận, UPDATE 1 lần lúc trả; không ghi đè được; tối đa 10 ảnh mỗi phần |
| `reviews` | Đánh giá | + trigger chỉ cho đơn `completed`, `updated_at` |

## 3. Quy tắc DB tự đảm bảo

| Quy tắc | Cơ chế | Lỗi PostgreSQL → HTTP |
|---|---|---|
| Không trùng lịch cùng xe, kể cả **30 phút đệm** sau mỗi lượt | `EXCLUDE` trên `[start_at, blocked_until)` | `23P01` → 409 |
| Mỗi khách tối đa **1 đơn chờ thanh toán** (chống giữ hết xe) | partial unique index | `23505` → 409 |
| Đơn mới luôn bắt đầu ở `pending_payment` | trigger | `23514` → 400 |
| Xe phải đang ở đúng trạm khi đặt | trigger (chỉ lúc INSERT, nên chuyển xe sang trạm khác không làm hỏng lịch sử) | `23514` → 400 |
| Chuyển trạng thái hợp lệ (xem mục 4) | trigger | `23514` → 409 |
| Đã thanh toán thì không sửa được giờ / giá | trigger | `23514` → 409 |
| `ongoing`/`completed` phải có giờ nhận; `completed` ⇔ có giờ trả; `cancelled` ⇔ có `cancelled_at` | CHECK | `23514` |
| Số tiền payment = `total_fee_vnd` | trigger | `23514` → 400 |
| Tối đa 1 payment `succeeded`/đơn; đã trả tiền phải có mã giao dịch | partial unique + CHECK | `23505` / `23514` |
| Webhook gửi lại nhiều lần chỉ xử lý 1 lần | `payment_events.idempotency_key` UNIQUE | `ON CONFLICT DO NOTHING` |
| Review chỉ cho đơn `completed`; báo cáo `pickup`/`return` đúng giai đoạn | trigger | `23514` → 400 |

Backend **vẫn phải** kiểm tra: quyền sở hữu (`customer_id` lấy từ JWT), `start_at` ở tương lai và trong giờ mở cửa trạm, tính lại giá, xác thực chữ ký webhook.

## 4. Vòng đời đơn

```
pending_payment ──► confirmed ──► ongoing ──► completed
      │                 │
      ├──► expired      └──► cancelled   (MVP: API chỉ cho hủy khi pending_payment)
      └──► cancelled
```

- `pending_payment` giữ xe 15 phút (`payment_deadline`). Job chạy mỗi phút đổi thành `expired` (query B); lúc tạo đơn cũng expire trước các hold đã quá hạn của khách và xe đó (query C1).
- `cancelled`/`expired` trả slot; các trạng thái còn lại giữ slot.
- Xe **trả trễ** (`ongoing` và đã quá `blocked_until`) bị ẩn khỏi kết quả tìm kiếm cho đến khi trả. Xe đang được thuê bình thường **vẫn đặt được cho các ngày sau**. Đây là lỗi của query A ở v1, v2 đã sửa.

## 5. Luồng thanh toán (queries D, E)

1. **D** - tạo payment attempt; số tiền lấy từ `bookings.total_fee_vnd`, `provider_order_id` gửi sang cổng (`vnp_TxnRef` / `orderId`).
2. Cổng gọi IPN. Trong **một transaction**:
   - **E1** ghi `payment_events`. Nếu `ON CONFLICT` không trả về dòng nào, event này đã xử lý: trả OK cho cổng và dừng.
   - **E2** `SELECT ... FOR UPDATE` payment + booking.
   - Thành công và booking vẫn `pending_payment`, chưa quá deadline → **E3a** (payment `succeeded` + booking `confirmed`).
   - Thành công nhưng booking đã `expired`/`cancelled` → **E3b** `refund_required`, không xác nhận đơn vì slot có thể đã thuộc người khác.
   - Thất bại → **E3c**.
   - **E4** đánh dấu event đã xử lý.
3. **J** liệt kê các khoản `refund_required` để hoàn tiền thủ công trong sandbox.

Không bao giờ xác nhận đơn dựa trên kết quả app Android gửi về; chỉ tin IPN đã kiểm tra chữ ký.

## 6. Ghi chú thiết kế

- **`blocked_until`** do trigger tính (`end_at + buffer_minutes`). Không dùng được generated column vì `timestamptz + interval` không phải hàm immutable. Query A dùng cùng 30 phút đệm. Nếu đổi giá trị mặc định thì phải đổi cả hai chỗ.
- **Giờ mở cửa** là giờ địa phương (`Asia/Ho_Chi_Minh`), NULL = 24/7. Backend kiểm tra `start_at`/`end_at` nằm trong giờ mở cửa.
- **Xóa tài khoản:** Google Play yêu cầu app có đăng ký tài khoản phải cho người dùng xóa tài khoản. Khi xóa: đặt `account_status = 'deleted'`, `deleted_at = now()`, thay email bằng `deleted+<id>@ridego.invalid`, xóa phone/tên. Đơn và payment được giữ lại để đối soát.
- **Đăng nhập:** MVP chỉ dùng access token JWT, không lưu phiên trong DB. Muốn đăng xuất từ xa / thu hồi phiên thì sau này thêm bảng `refresh_tokens`.
- **Giá:** tiền là `BIGINT` VND; thời gian là `TIMESTAMPTZ`, client tự hiển thị theo múi giờ.
- **Ảnh xe:** ảnh gắn với từng xe (`vehicle_images.vehicle_id`), không gắn với mẫu xe, nên chiếc Vision trắng chỉ hiện ảnh xe trắng của chính nó. `sort_order = 0` là ảnh bìa. Query A, I, I2 trả ảnh dạng mảng JSON trong cùng một lần truy vấn (không N+1). Mỗi xe mới thêm vào nên có ít nhất 1 ảnh.
- **`handover_reports`** (1–1 với `bookings`, `booking_id` UNIQUE) là dữ liệu khách tự khai, không phải xác nhận của nhân viên. Lúc nhận xe INSERT dòng với các cột `pickup_*` (query G3); lúc trả xe UPDATE các cột `return_*` đúng 1 lần (G4). Trigger chặn sửa phần đã khai và kiểm tra đơn đúng giai đoạn; số km lúc trả phải ≥ lúc nhận.

## 7. Chạy thử local

```bash
createdb ridego
psql -d ridego -v ON_ERROR_STOP=1 -f schema.sql
psql -d ridego -v ON_ERROR_STOP=1 -f seed.sql
```

Tài khoản demo: `an.demo@ridego.test` / `binh.demo@ridego.test`, mật khẩu `Demo@123`.

Seed có sẵn: 1 đơn `completed` (có payment, 2 báo cáo, review), 1 đơn `confirmed` sắp tới, 1 đơn `pending_payment`.

`queries.sql` là các câu lệnh có tham số `$1, $2...` để dùng trong NestJS repository. **Không** chạy cả file bằng psql.

Đã kiểm tra trên PostgreSQL 16: schema + seed chạy sạch, tất cả câu lệnh trong `queries.sql` prepare được, và các trường hợp sai (trùng lịch trong thời gian đệm, giữ 2 đơn, sai trạm, nhảy trạng thái, sửa giá sau thanh toán, sai số tiền, review đơn chưa xong, webhook trùng) đều bị chặn.

## 8. Thứ tự triển khai

- **Phase 1:** `users` - đăng ký, đăng nhập (JWT), hồ sơ, xóa tài khoản.
- **Phase 2:** `stations`, `vehicle_models`, `vehicles`, `vehicle_images` - danh sách xe kèm ảnh (query I), chi tiết xe (I2).
- **Phase 3:** `bookings` - tìm xe trống (A), tạo đơn (C), hủy (F), lịch sử (H), job hết hạn (B).
- **Phase 4:** `payments`, `payment_events` - sandbox VNPay/MoMo, IPN, idempotency (D, E, J).
- **Phase 5:** `handover_reports`, `reviews` - nhận/trả + tự báo cáo (G1–G4), đánh giá.

Từ đây trở đi nên quản lý schema bằng migration (TypeORM / Prisma / node-pg-migrate) thay vì chạy lại `schema.sql`.

## 9. Mở rộng sau MVP

Staff/admin + phân quyền, `refunds`, tiền cọc, `maintenance_records`, phí trả trễ, trả xe khác trạm, khuyến mãi, lịch sử trạng thái đơn (`booking_status_history`).
