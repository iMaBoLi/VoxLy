# VoxLy

تبدیل گفتار به متن روی گوشی اندروید، کاملاً آفلاین، با مدل‌های [TinyASR](https://huggingface.co/TelegramMessenger/TinyASR). متن در حین صحبت زنده نوشته می‌شود.

**وضعیت: کد نوشته شده ولی هنوز کامپایل و تست نشده است.**

## قابلیت‌ها
متن زنده، موج صدا، ده‌ها زبان (فارسی پیش‌فرض)، کلمات کلیدی، پاراگراف‌بندی، تاریخچه، ویرایش، کپی، اشتراک‌گذاری، ذخیره فایل، حالت دقت بالا، تم روشن و تیره.

## ساخت
لازم است: JDK 17، Android SDK 35، NDK 27.2.12479018، Rust 1.85 یا بالاتر.

```sh
rustup target add aarch64-linux-android
cargo install cargo-ndk
./gradlew assembleRelease
```

خروجی: `app/build/outputs/apk/release/app-release.apk` (اندروید ۸ به بالا، ۶۴ بیتی).

## مجوز
GPL-3.0 (فایل `LICENSE`). [tinyasr](https://github.com/dkaraush/tinyasr) در `native/tinyasr/` با همین مجوز. فونت وزیرمتن با [SIL OFL](docs/OFL-Vazirmatn.txt).
