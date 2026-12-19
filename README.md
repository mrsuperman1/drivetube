# DriveTube

> 📥 **Tải APK:** https://github.com/mrsuperman1/drivetube/releases
>
> Mở bản mới nhất, vào mục *Assets*, tải file `DriveTube-vX.Y.apk` về điện thoại rồi cài. Xem thêm ở mục [Tải APK](#tải-apk).

App Android nghe nhạc từ YouTube / YouTube Music, làm để dùng khi lái xe:

- Phát nền khi tắt màn hình.
- Điều khiển được từ màn hình khóa, tai nghe Bluetooth và nút trên vô-lăng.
- Hiện trên **Android Auto** như một app nghe nhạc: duyệt playlist, tìm kiếm, ra lệnh bằng giọng nói.

App chỉ phát **âm thanh**, không phát video. Dữ liệu lấy qua [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), nên không cần tài khoản Google hay API key.

| Thông tin | Giá trị |
|---|---|
| Application ID / namespace | `com.pdb.drivetube` |
| Android tối thiểu | 8.0 (API 26) |
| Target / compile SDK | 36 / 37 |
| Ngôn ngữ / UI | Kotlin, Jetpack Compose |
| Phát nhạc | Media3 (ExoPlayer + MediaLibraryService) |

---

## Tải APK

Không muốn tự build thì tải APK dựng sẵn ở trang **Releases**: https://github.com/mrsuperman1/drivetube/releases (bản mới nhất: [releases/latest](https://github.com/mrsuperman1/drivetube/releases/latest)). Mở mục *Assets*, tải file `DriveTube-vX.Y.apk` về điện thoại và mở để cài. Lần đầu, Android sẽ hỏi cho phép cài app từ nguồn không xác định, chọn cho phép.

Mọi bản trên Releases được ký cùng một khóa, nên bản mới cài đè lên bản cũ được mà không mất dữ liệu. Riêng APK bạn tự build ở máy được ký bằng debug key, nên không cài đè được lên bản tải từ Releases (và ngược lại): phải gỡ bản kia trước.

### Phát hành bản mới (cho người giữ repo)

APK được GitHub Actions ([`.github/workflows/release.yml`](.github/workflows/release.yml)) tự build và đưa lên Releases mỗi khi push một tag bắt đầu bằng `v`:

```bash
# Tăng versionCode / versionName trong app/build.gradle.kts trước, rồi:
git tag v0.4
git push origin v0.4
```

Workflow cần 4 secret trong *Settings → Secrets and variables → Actions*: `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`.

---

## 1. Build

### Cần có

- **Android Studio** bản mới (hỗ trợ AGP 9.x), có cài Android SDK Platform 37.
- **JDK 17 trở lên**. JDK đi kèm Android Studio là đủ.
- Có Internet ở lần build đầu để tải Gradle 9.4.1 và thư viện. NewPipeExtractor được tải từ JitPack.

### Build bằng Android Studio

1. Chọn **File → Open**, rồi mở thư mục `appyoutube`.
2. Chờ Gradle sync xong.
3. Cắm điện thoại (đã bật USB debugging), chọn máy ở thanh trên cùng rồi bấm **Run ▶**.

### Build bằng dòng lệnh

```bash
cd appyoutube

# APK debug
./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk

# APK release (đã ký bằng debug key, cài thẳng được)
./gradlew assembleRelease
# → app/build/outputs/apk/release/app-release.apk

# Build và cài luôn vào điện thoại đang cắm
./gradlew installDebug
```

Nếu Gradle báo không tìm thấy SDK, tạo file `local.properties` ở thư mục gốc:

```properties
sdk.dir=/Users/<tên-user>/Library/Android/sdk
```

### Cài APK thủ công

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Nếu máy đang nối adb qua cả USB lẫn Wi‑Fi, phải chọn máy bằng `-s`. Ví dụ: `adb -s <serial> install -r ...` (xem serial bằng `adb devices`).

> Từ bản này application ID đổi từ `com.mrphuc.drivetube` sang `com.pdb.drivetube`, nên Android coi đây là một app mới: bản cũ không được cập nhật đè mà sẽ nằm song song. Gỡ bản cũ bằng `adb uninstall com.mrphuc.drivetube`. Thư viện, playlist và cài đặt trong bản cũ không tự chuyển sang.

> **Lưu ý:** bản release được ký bằng debug key, vì app dùng cá nhân. Không đưa bản này lên Play Store.

### Chạy test

Test kiểm tra phần Android Auto (browse tree, tìm kiếm qua `MediaBrowserCompat`) là instrumented test, nên cần cắm máy:

```bash
./gradlew connectedDebugAndroidTest
```

---

## 2. Hướng dẫn sử dụng trên điện thoại

App có 2 tab ở thanh dưới: **Tìm kiếm** và **Playlist**. Thanh phát nhạc nằm ở đáy màn hình.

### Tìm và phát nhạc

- Gõ tên bài hoặc ca sĩ vào ô **Tìm kiếm trên YouTube**. Trong lúc gõ sẽ có gợi ý hiện ra.
- Có thể bấm nút micro để tìm bằng giọng nói. Máy cần có app nhận giọng nói của Google.
- Chọn nguồn tìm:
  - **YouTube Music**: kết quả gọn, chủ yếu là bài hát. Nên dùng cái này để nghe nhạc.
  - **YouTube**: tìm video thường, kết quả hiện dạng thẻ có ảnh lớn.
- **Chạm** vào một bài để phát.
- **Nhấn giữ** một bài để thêm vào playlist.

### Thanh phát nhạc

- Có các nút **⏮ / ⏯ / ⏭** cỡ lớn, dễ bấm khi đang ở trên xe.
- Chạm vào **tên bài** để lưu bài đang phát vào playlist.

### Playlist

- **+ Tạo playlist**: tạo playlist trống, rồi thêm bài bằng cách nhấn giữ bài hát.
- **Nhập từ YouTube**: dán link dạng `https://youtube.com/playlist?list=…`. Nếu trong clipboard đang có link YouTube thì app tự điền sẵn.
- Trong một playlist:
  - **▶ Phát tất cả** hoặc **Trộn bài** (phát ngẫu nhiên).
  - **Cập nhật từ YouTube**: tải lại danh sách bài, chỉ có với playlist được nhập từ YouTube.
  - Nhấn giữ một bài, chọn **Xoá khỏi playlist** để bỏ bài đó.
- **Xoá playlist** chỉ xoá trong DriveTube, không ảnh hưởng tới playlist trên YouTube.

### Chia sẻ từ app YouTube

Trong app YouTube, bấm **Chia sẻ → DriveTube**:

- Nếu là **link playlist**: app tự nhập thành playlist mới.
- Nếu là **link video**: app phát ngay.

### Tự phát bài liên quan

Công tắc **Tự phát bài liên quan** nằm ở tab **Playlist** và được bật sẵn. Khi bật, khi danh sách sắp hết bài, app tự thêm khoảng 10 bài YouTube gợi ý, để nhạc không bị dừng giữa đường. App sẽ bỏ qua:

- bài trùng với bài đã có trong danh sách,
- bài vừa nghe gần đây,
- bài ngắn hơn 1 phút (shorts) hoặc dài hơn 15 phút (các video tổng hợp).

### Phát nền

- Tắt màn hình hoặc chuyển sang app khác thì nhạc vẫn phát. Điều khiển được từ thông báo và màn hình khóa.
- Vuốt tắt app khi đang phát thì nhạc vẫn tiếp tục. Nếu đang dừng thì app tắt hẳn.
- Rút tai nghe hoặc ngắt Bluetooth thì nhạc tự dừng.
- Khi Google Maps đọc chỉ đường hoặc có cuộc gọi, nhạc tự nhỏ lại hoặc tạm dừng.
- Nếu link nhạc hết hạn (lỗi 403), app tự lấy link mới, thử tối đa 2 lần. Vẫn lỗi thì app bỏ qua bài đó và phát bài tiếp theo.

---

## 3. Dùng trên Android Auto

Cắm điện thoại vào xe (hoặc kết nối Android Auto không dây), rồi mở **DriveTube** trong danh sách app nhạc. Màn hình xe có 3 mục:

| Mục | Nội dung |
|---|---|
| **Playlist** | Các playlist đã tạo hoặc nhập trên điện thoại |
| **Nghe gần đây** | 50 bài nghe gần nhất |
| **Tìm gần đây** | 20 từ khóa tìm gần nhất. Chạm vào để xem lại kết quả |

- Chạm một bài trong danh sách: app phát cả danh sách đó, bắt đầu từ bài vừa chọn.
- Bấm **🔍** trên màn hình xe để tìm. App ưu tiên tìm trên YouTube Music trước.
- Ra lệnh bằng giọng nói: *"Ok Google, phát Sơn Tùng trên DriveTube"*. Nếu chỉ nói *"Ok Google, phát nhạc trên DriveTube"* mà không kèm tên bài, app phát lại các bài nghe gần đây.

> **Mẹo:** Nên chuẩn bị playlist trên điện thoại trước khi đi. Đang lái xe thì chọn bài trong mục Playlist dễ hơn gõ tìm kiếm.

### Lần đầu cài app (chưa có trên Play Store)

Android Auto mặc định ẩn các app không cài từ Play Store. Để DriveTube hiện ra:

1. Mở **Settings → Android Auto** trên điện thoại.
2. Kéo xuống cuối, bấm vào dòng **Version** khoảng 10 lần để bật chế độ developer.
3. Bấm menu **⋮**, chọn **Developer settings**, rồi bật **Unknown sources**.
4. Ngắt kết nối với xe rồi kết nối lại.

---

## 4. Test Android Auto trên máy tính (DHU)

Không cần ra xe: **Desktop Head Unit (DHU)** giả lập màn hình xe ngay trên Mac.

1. **Cài DHU:** Android Studio → SDK Manager → tab **SDK Tools**, tick **Android Auto Desktop Head Unit Emulator**.
2. **Bật trên điện thoại:**
   - Làm 3 bước đầu ở mục "Lần đầu cài app" phía trên.
   - Bấm menu **⋮**, chọn **Start head unit server**. Trên thanh thông báo sẽ có dòng "Head unit server is running".
3. **Cắm cáp USB.** Kết nối qua Wi‑Fi dễ bị rớt.
4. **Chạy trên Mac**, trong Terminal:

   ```bash
   adb -s <serial-USB> forward tcp:5277 tcp:5277
   cd ~/Library/Android/sdk/extras/google/auto/
   ./desktop-head-unit
   ```

   Nếu thấy dòng `SSL negotiation finished successfully` là đã kết nối được, và cửa sổ màn hình xe sẽ hiện lên. Gõ `quit` hoặc bấm Ctrl+C để tắt.

**Xử lý lỗi thường gặp**

| Hiện tượng | Cách xử lý |
|---|---|
| `adb: more than one device` | Máy đang nối cả USB lẫn Wi‑Fi. Thêm `-s <serial>` vào lệnh adb |
| `Failed to read from transport - disconnect` | Server trên điện thoại đã tắt. Bấm **Stop** rồi **Start head unit server** lại, sau đó chạy DHU |
| DHU kết nối rồi tự thoát ngay | Phải chạy trong cửa sổ Terminal thật, không chạy ngầm được |
| Kết nối rồi bị ngắt | Mở khóa điện thoại và bấm **Allow/Accept** ở hộp thoại xin quyền của Android Auto |
| Không thấy DriveTube trên màn hình xe | Kiểm tra đã bật **Unknown sources** chưa, rồi tắt DHU và chạy lại |

Kiểm tra server trên điện thoại có đang chạy không (phải thấy cổng `5277` ở trạng thái `LISTEN`):

```bash
adb -s <serial> shell "netstat -ltn | grep 5277"
```

---

## 5. Cấu trúc code

```
app/src/main/java/com/pdb/drivetube/
├── App.kt                       # Khởi tạo Library và NewPipe (kết quả tiếng Việt, khu vực VN)
├── data/
│   ├── YouTubeRepository.kt     # Tìm kiếm, gợi ý, playlist (NewPipeExtractor)
│   ├── Library.kt               # Lưu playlist, lịch sử, từ khóa, cài đặt (SharedPreferences)
│   ├── NewPipeDownloader.kt     # Cầu nối HTTP cho NewPipe
│   └── Http.kt                  # OkHttp client dùng chung
├── playback/
│   ├── PlaybackService.kt       # MediaLibraryService: phát nền, browse tree Android Auto, giọng nói, tự phát bài liên quan
│   ├── StreamResolver.kt        # Lấy link audio thật từ link YouTube (lúc phát mới lấy, có cache)
│   ├── ChunkedDataSource.kt     # Tải stream theo từng đoạn
│   ├── YouTubeStreamInterceptor.kt
│   ├── ArtworkProvider.kt       # Trả ảnh bìa qua content://, vì Android Auto không tải ảnh http
│   └── MediaItems.kt            # Chuyển Song ↔ MediaItem
└── ui/                          # Jetpack Compose: HomeScreen, LibraryScreen, PlayerBar, ViewModel…
```

Phần khai báo Android Auto nằm ở:

- `AndroidManifest.xml`: thẻ meta-data `com.google.android.gms.car.application`, và service khai báo action `android.media.browse.MediaBrowserService`.
- `res/xml/automotive_app_desc.xml`: khai báo `<uses name="media" />`.

Dữ liệu (playlist, lịch sử) chỉ lưu trên máy. Gỡ app là mất hết.

## License

Copyright (C) 2026 mrsuperman1

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version. See [LICENSE](LICENSE) for the full text.

DriveTube uses [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), which is licensed under GPL-3.0.
