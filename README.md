# Beatify – Ứng dụng nghe nhạc phong cách Spotify (Java + XML, Material Design 3)

Package `com.example.spotifyclone` · Min SDK 24 · Compile/Target SDK 34 · AGP 8.2.2 · Gradle 8.2 · JDK 17

Toàn bộ giao diện (chuỗi chữ, lời bài hát, hộp thoại, thông báo) đều bằng **tiếng Việt**.
Các chuỗi nằm trong `app/src/main/res/values/strings.xml`; lời bài hát nằm trong `model/SongRepository.java`.

## 1. Mở và chạy dự án
1. Giải nén `SpotifyCloneApp.zip`.
2. Android Studio (Hedgehog 2023.1.1 trở lên) -> **File > Open** -> chọn thư mục `SpotifyCloneApp`.
3. Chờ **Gradle Sync** (lần đầu cần internet). Nếu Studio hỏi tạo/cập nhật Gradle wrapper thì chọn đồng ý.
4. Chọn máy ảo hoặc điện thoại thật rồi bấm **Run**.

## 2. Tệp âm thanh trong `app/src/main/res/raw/`
Ứng dụng phát nhạc thật bằng `MediaPlayer` từ các tệp `.mp3`. Tên tệp phải đúng như sau
(chữ thường, dấu gạch dưới, không có khoảng trắng):

| Bài hát | Tên tệp |
|---|---|
| Neon Skyline | `neon_skyline.mp3` |
| Sugar Rush | `sugar_rush.mp3` |
| Ocean Drift | `ocean_drift.mp3` |
| Quiet Rooms | `quiet_rooms.mp3` |
| Rainy Window | `rainy_window.mp3` |
| Cassette Dreams | `cassette_dreams.mp3` |
| Power Hour | `power_hour.mp3` |
| Run The Block | `run_the_block.mp3` |
| Paper Planes | `paper_planes.mp3` |
| Golden Hour | `golden_hour.mp3` |
| Midnight Cypher | `midnight_cypher.mp3` |
| City Lights | `city_lights.mp3` |

* Dự án đã có sẵn 12 bản nhạc mẫu ngắn (âm thanh tổng hợp) với đúng các tên trên, nên chạy là có tiếng ngay.
* Muốn dùng nhạc của bạn: **chép đè** lên tệp cùng tên (giữ đuôi `.mp3`).
  Không thêm tệp cùng tên với đuôi khác (`.wav`, `.ogg`) vì Android sẽ báo lỗi trùng tài nguyên.
* Muốn đổi tên bài, nghệ sĩ, lời bài hát, thông tin sáng tác: sửa mảng `DATA` trong `model/SongRepository.java`.
* Thiếu tệp âm thanh thì ứng dụng không bị lỗi: bài hát vẫn hiện trong danh sách và có thông báo cho biết tệp còn thiếu.

## 3. Vị trí cài đặt từng yêu cầu
| Yêu cầu | Vị trí |
|---|---|
| Options Menu + SubMenu (Sắp xếp bài hát) | `res/menu/menu_main.xml`, `MainActivity.onCreateOptionsMenu / onOptionsItemSelected` |
| Context Menu (nhấn giữ: Phát tiếp theo, Thêm vào hàng chờ, Thêm vào danh sách phát, Bài hát đã thích, Chi tiết, Chia sẻ) | `res/menu/menu_context.xml`, tạo trong `SongAdapter.onBindViewHolder`, xử lý trong `MainActivity.onContextItemSelected` |
| Bottom Navigation (Trang chủ / Tìm kiếm / Thư viện) | `res/menu/menu_bottom_nav.xml`, `MainActivity.setupBottomNav` |
| 3 Activity | `MainActivity`, `PlayerActivity`, `SongDetailActivity` |
| Explicit Intent + Parcelable | `MainActivity.openPlayer / openDetail`, `PlayerActivity` (nút chi tiết), `SongDetailActivity` (nút Phát), `model/Song.java` |
| Implicit Intent (chia sẻ) | `util/ShareHelper.shareSong` (ACTION_SEND + chooser) |
| Giao diện tạo bằng code Java | `MainActivity.buildLibraryChips` (chip lọc Thư viện), `SongDetailActivity.buildCredits` (các dòng thông tin sáng tác), `PlayerActivity.updateSleepChip` (chip hẹn giờ tắt) |
| MediaPlayer dùng chung + OnCompletionListener (theo Ngẫu nhiên/Lặp lại) | `manager/PlayerManager` |
| OnClick / OnLongClick | `SongAdapter`, `CollectionAdapter`, `MainActivity`, `PlayerActivity` |
| OnSeekBarChangeListener | `PlayerActivity.setupSeekBar` |
| Trang chủ: lời chào theo giờ, lưới 2 cột, danh sách ngang, danh sách dọc | `res/layout/panel_home.xml`, `MainActivity.refreshHome` |
| Tìm kiếm: SearchView thời gian thực + thẻ thể loại nhiều màu | `res/layout/panel_search.xml`, `MainActivity.refreshSearch` |
| Thư viện: Bài hát đã thích, tạo danh sách phát (AlertDialog), chip lọc | `manager/LibraryStore`, `MainActivity.showCreatePlaylistDialog` |
| Mini-player (thích, phát/dừng, thanh tiến trình, chạm để trượt lên) | `res/layout/activity_main.xml`, `MainActivity.setupMiniPlayer` |
| Đang phát: nền gradient, SeekBar, ngẫu nhiên/trước/phát/sau/lặp lại, lời bài hát | `res/layout/activity_player.xml`, `PlayerActivity` |
| Hàng chờ (BottomSheetDialog) | `PlayerActivity.showQueueSheet`, `res/layout/sheet_queue.xml` |
| Hẹn giờ tắt (AlertDialog: 5 / 15 / 30 phút / Hết bài hát) | `PlayerActivity.showSleepTimerDialog`, `PlayerManager` |
| Ảnh bìa xoay, dừng đúng góc khi tạm dừng | `PlayerActivity.setupDisc / updatePlayState` (ObjectAnimator pause/resume) |
| Hiệu ứng equalizer trên bài đang phát | `view/EqualizerView`, `SongAdapter` |
| Tim nảy, hiệu ứng nhấn thu nhỏ | `util/AnimUtils` |
| Chuyển màn hình trượt lên / trượt ngang | `res/anim/*`, các lệnh `overridePendingTransition(...)` |

## 4. Ghi chú
* Bài hát đã thích, danh sách phát và nghe gần đây được lưu bằng SharedPreferences (`LibraryStore`).
  Mọi nút tim (mini-player, trình phát, danh sách, chi tiết) đều đi qua lớp này nên luôn đồng bộ.
* Một `MediaPlayer` duy nhất nằm trong singleton `PlayerManager`, dùng chung cho mọi màn hình.
  Nhạc chỉ phát khi tiến trình ứng dụng còn sống (chưa có Service hay thông báo nền).
* Ảnh bìa được tạo bằng code từ các gradient nên không cần tệp ảnh.
* Nút "Hủy" của hộp thoại dùng chuỗi riêng của ứng dụng (`R.string.cancel`) nên luôn là tiếng Việt, kể cả khi máy đặt ngôn ngữ khác.
