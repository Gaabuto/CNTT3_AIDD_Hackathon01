# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 01
- **Họ và tên:** Nguyễn Trần Bảo Khánh
- **Lớp:** CNTT3
- **Link repository GitHub:** https://github.com/Gaabuto/CNTT3_AIDD_Hackathon01
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** Java 17; Node.js (chưa ghi nhận phiên bản)

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

```text
AGENTS.md
docs/spec.md
docs/plan.md
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Lọc theo tên, huỷ đơn)

Các lệnh và phản hồi thực tế sau khi khởi động backend:

```shell
curl.exe -sS -i "http://localhost:8080/api/stays?name=%20milo%20"
```

```text
HTTP/1.1 200
{"stays":[{"id":1,"petName":"Milo","ownerName":"Nguyen Minh Anh","kennelType":"SMALL","checkInDate":"2026-12-27","nights":2,"totalPrice":400000,"status":"CANCELLED","rescheduleCount":1,"totalFee":0,"discount":0,"finalAmount":0,"completedDate":null}]}
```

```shell
curl.exe -sS -i "http://localhost:8080/api/stays?status=UNKNOWN"
```

```text
HTTP/1.1 400
{"error":"Invalid status"}
```

```shell
curl.exe -sS -i -X POST http://localhost:8080/api/stays/1/cancel
curl.exe -sS -i -X POST http://localhost:8080/api/stays/1/cancel
```

```text
Lần 1: HTTP/1.1 409
{"error":"Only BOOKED stays can be cancelled"}

Lần 2: HTTP/1.1 409
{"error":"Only BOOKED stays can be cancelled"}
```

**Lưu ý về dữ liệu:** yêu cầu dự kiến lần hủy đầu trả `200`, lần hai trả `409`, nhưng dữ liệu thực tế khi backend khởi động đã có order 1 ở trạng thái `CANCELLED`, pickup `2026-12-27`, `rescheduleCount=1`. Vì vậy cả hai lần gọi đều trả `409`; không reset hay sửa dữ liệu mẫu trong quá trình lấy bằng chứng.

---

## 3. Bằng chứng chạy thật – mục 4.2 (Đổi lịch và lịch sử)

Payload JSON được gửi từ file bằng `curl.exe --data-binary @<file>`; file chứa `{"newDate":"2026-12-28"}` cho order 2 và `{"newDate":"2026-12-27"}` cho order 14.

```shell
curl.exe -sS -i -X POST http://localhost:8080/api/stays/2/reschedule -H "Content-Type: application/json" --data-binary "@C:\Users\Admin\.copilot\session-state\16f33000-808b-4163-bd58-4e7b7a1452b1\files\reschedule-28.json"
```

```text
HTTP/1.1 409
{"error":"Only BOOKED stays can be rescheduled"}
```

```shell
curl.exe -sS -i -X POST http://localhost:8080/api/stays/14/reschedule -H "Content-Type: application/json" --data-binary "@C:\Users\Admin\.copilot\session-state\16f33000-808b-4163-bd58-4e7b7a1452b1\files\reschedule-27.json"
```

```text
HTTP/1.1 409
{"error":"Only BOOKED stays can be rescheduled"}
```

Order 2 was already `CANCELLED` and order 14 was already `COMPLETED`, so the requested order 2 success and order 14 past-pickup-specific response could not be reproduced against the current database. MySQL history was queried directly:

```shell
mysql --no-defaults --host=localhost --user=root --database=pawcare_db --batch --raw --execute="SELECT id, stay_id, old_date, new_date, notice_days, fee, created_date FROM reschedule_histories WHERE stay_id IN (1,2,14) ORDER BY id;"
```

```text
id	stay_id	old_date	new_date	notice_days	fee	created_date
1	1	2026-12-25	2026-12-27	5	0	2026-12-20
2	2	2026-12-22	2026-12-28	2	90000	2026-12-20
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Hoàn tất đơn và báo cáo)

Payload JSON được gửi từ file bằng `curl.exe --data-binary @<file>`; file chứa `{"loyaltyCode":"PAW10"}`.

```shell
curl.exe -sS -i -X POST http://localhost:8080/api/stays/20/complete -H "Content-Type: application/json" --data-binary "@C:\Users\Admin\.copilot\session-state\16f33000-808b-4163-bd58-4e7b7a1452b1\files\paw10.json"
```

```text
HTTP/1.1 409
{"error":"Only BOOKED stays can be completed"}
```

Order 20 was already `COMPLETED` in the running database; therefore its requested successful completion could not be repeated.

```shell
curl.exe -sS -i -X POST http://localhost:8080/api/stays/13/complete -H "Content-Type: application/json" --data-binary "@C:\Users\Admin\.copilot\session-state\16f33000-808b-4163-bd58-4e7b7a1452b1\files\paw10.json"
```

```text
HTTP/1.1 400
{"error":"PAW10 requires a stay of at least 2 nights"}
```

```shell
curl.exe -sS -i "http://localhost:8080/api/reports/daily?date=2026-12-19"
```

```text
HTTP/1.1 200
{"capacity":{"SMALL":{"remaining":4,"booked":0},"LARGE":{"remaining":3,"booked":1}},"revenue":{"totalFee":60000,"discount":40000,"totalPrice":650000,"count":2,"finalAmount":670000},"date":"2026-12-19"}
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `cancelStay`: bỏ kiểm tra `stay.getStatus() != StayStatus.BOOKED`, sau đó luôn gọi `stay.setStatus(StayStatus.CANCELLED)`. | Hủy order **5 (Max)** đang `COMPLETED` sẽ đổi trạng thái thành `CANCELLED` và trả thành công thay vì `409`. | Chỉ cho phép hủy khi trạng thái là `BOOKED`; các trạng thái còn lại trả `409`. |
| 2 | `long daysBefore = ChronoUnit.DAYS.between(stay.getCheckInDate(), newDate);` rồi dùng `daysBefore` để tính phí và kiểm tra ngày pickup cũ. | Với order **3 (Lucky)**, pickup là `2026-12-20` (TODAY); đổi đến `2026-12-27` cho kết quả `7` và phí `0`, trong khi notice days phải là `0` và phí đúng là `150000`. Với order **14 (Rex)**, pickup `2026-12-16` đã qua; đổi đến `2026-12-27` làm chênh lệch dương và bỏ lọt lỗi past pickup, thay vì `409`. | Tìm stay và kiểm tra trạng thái trước; kiểm tra date input; sau đó tính `noticeDays = oldPickupDate - TODAY`, trả `409` nếu pickup cũ trước TODAY, và tính fee tiers từ `noticeDays`. |
| 3 | `countByCheckInDateAndStatus(newDate, StayStatus.BOOKED)` không lọc theo `kennelType`. | Orders **6–9** lấp 4 SMALL slots ngày `2026-12-26`; chuyển order **3 (LARGE)** đến ngày đó bị trả `409` sai dù LARGE còn chỗ. | Đếm theo pickup date, kennel type của stay và trạng thái `BOOKED`; chỉ so capacity của đúng loại chuồng. |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Commit đầu tiên của các bước p1–p3 là `2a4700b`; dưới đây là kết quả diff từ commit này đến HEAD.

```text
Kết quả git diff --stat 2a4700b..HEAD:
.idea/.gitignore                                   |  10 +
 .idea/dataSources.xml                              |  17 ++
 .idea/misc.xml                                     |   6 +
 .idea/modules.xml                                  |   8 +
 .idea/starter-kit.iml                              |   9 +
 .idea/vcs.xml                                      |   6 +
 .../com/pawcare/controller/ReportController.java   |  23 ++
 .../com/pawcare/controller/StayController.java     |  34 ++-
 .../java/com/pawcare/dto/CompleteStayRequest.java  |   8 +
 .../com/pawcare/dto/RescheduleStayRequest.java     |  13 ++
 .../java/com/pawcare/model/RescheduleHistory.java  |  87 ++++++++
 .../src/main/java/com/pawcare/model/Stay.java      |  24 +--
 .../repository/RescheduleHistoryRepository.java    |  10 +
 .../com/pawcare/repository/StayRepository.java     |   3 +
 .../main/java/com/pawcare/service/StayService.java | 182 +++++++++++++++-
pawcare-clinic/frontend/src/App.jsx                | 237 ++++++++++++++++++++-
pawcare-clinic/frontend/src/api/staysApi.js        |  48 ++++-
pawcare-clinic/frontend/src/styles.css             |  10 +
18 files changed, 709 insertions(+), 26 deletions(-)
```

Các đường dẫn trong diff gồm mã backend và frontend; `.idea/` cũng xuất hiện trong diff từ commit `8769985` dưới dạng metadata IDE. Không có thay đổi `database/init.sql` hoặc `.env`; POST create hiện tại được giữ nguyên và các thay đổi GET là bộ lọc đã yêu cầu.

```text
Kết quả git log --oneline:
4531b8a Add completion and daily report UI
ab5522e Add rescheduling and history to stays UI
827984f Add name filtering and stay cancellation UI
8769985 feat(backend): complete stay with loyalty code and daily report
1611510 Implement stay completion and daily reports
024bf95 p3 be2
33f2601 p2 be1
2a4700b p1
28a2410 chore: initial starter-kit (unchanged)
```

```text
Kết quả npm.cmd run build (chạy tại pawcare-clinic/frontend/):
> pawcare-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
transforming...
✓ 32 modules transformed.
rendering chunks...
computing gzip size...
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-RJ2-tgFm.css    1.48 kB │ gzip:  0.62 kB
dist/assets/index-Bnx4xbOb.js   150.98 kB │ gzip: 48.48 kB
✓ built in 858ms
```

```text
Kết quả git status sau khi điền phiếu:
On branch main
Your branch is up to date with 'origin/main'.

Changes not staged for commit:
  (use "git add <file>..." to update what will be committed)
  (use "git restore <file>..." to discard changes in working directory)
	modified:   submission.md

no changes added to commit (use "git add" and/or "git commit -a")
```
