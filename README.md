<p align="center">
  <img src="docs/banner.svg" alt="VoxLy: speak, and it types. Offline speech-to-text for Android." width="100%">
</p>

<p align="center">
  <a href="https://github.com/iMaBoLi/VoxLy/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/iMaBoLi/VoxLy?color=7C6CFF"></a>
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8%2B-35D0E5">
  <img alt="Offline" src="https://img.shields.io/badge/works-offline-111A33">
  <img alt="License GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-FF5A5F">
</p>

<p align="center">
  <b>Offline speech-to-text for Android. Speak, and it types.</b><br>
  <a href="https://github.com/iMaBoLi/VoxLy/releases/latest">دانلود آخرین نسخه</a> · <a href="CHANGELOG.md">تغییرات</a>
</p>

<div dir="rtl">

## VoxLy چیست؟

اپ تبدیل گفتار به متن برای اندروید، با موتور [TinyASR](https://huggingface.co/TelegramMessenger/TinyASR). مدل زبان را یک بار دانلود می‌کنید و بعد همه چیز روی خود گوشی انجام می‌شود. صدای شما هیچ‌وقت از گوشی خارج نمی‌شود.

</div>

<p align="center">
  <img src="docs/demo.svg" alt="Tap a message box, speak, and the words are typed live" width="100%">
</p>

<div dir="rtl">

## امکانات

| قابلیت | توضیح |
|---|---|
| 🎙️ متن زنده | کلمات همزمان با صحبت نوشته می‌شوند |
| 💬 تایپ در اپ‌های دیگر | تلگرام، اینستاگرام و هر باکس متنی |
| ✈️ ارسال با صدا | با گفتن «ارسال شود» پیام فرستاده می‌شود |
| 🔊 صدای گوشی | صدای بلندگو را بنویسد یا فیلتر کند |
| 🗣️ فرمان صوتی | «خط جدید»، «پاراگراف جدید»، «علامت سوال» (انگلیسی هم) |
| 📝 یادداشت‌ها | ویرایش، جستجو، سنجاق، کپی، اشتراک و ذخیره |
| 🌍 زبان‌ها | ده‌ها زبان، پیش‌فرض فارسی |
| 🎨 ظاهر | تم روشن، تیره و مشکی، رنگ‌بندی و اندازه متن |

</div>

<p align="center">
  <img src="docs/features.svg" alt="VoxLy: live voice spectrum, animated dock, voice typing in other apps" width="100%">
</p>

<div dir="rtl">

## نصب

1. فایل APK را از [صفحه ریلیزها](https://github.com/iMaBoLi/VoxLy/releases/latest) دانلود و نصب کنید (اندروید 8 به بالا، گوشی 64 بیتی).
2. اپ را باز کنید و مدل زبان را دانلود کنید (حدود 30 تا 40 مگابایت). اینترنت فقط برای همین لازم است.
3. اجازه میکروفون را بدهید و صحبت کنید.

## تایپ در اپ‌های دیگر

1. صفحه **Other apps** را باز کنید و مراحل را تا تیک خوردن همه انجام دهید.
2. اگر در اندروید 13 به بالا گزینه خاکستری بود: **App info ← ⋮ ← Allow restricted settings**
3. در هر اپی روی باکس متن بزنید و صحبت کنید.

- تا وقتی کیبورد باز است گوش می‌دهد. با لمس میکروفون شناور مکث می‌کند و می‌توانید آن را جابه‌جا کنید.
- اگر میکروفون شناور ظاهر نشد، **Always show the microphone** را روشن کنید.
- در فیلدهای رمز چیزی تایپ نمی‌کند.
- بعد از آپدیت، سرویس دسترس‌پذیری VoxLy را یک بار خاموش و روشن کنید.

### ارسال با صدا

پیام را بگویید، آخرش «**ارسال شود**» را اضافه کنید و کمی ساکت بمانید. از **Settings ← Send by voice** می‌توانید آن را خاموش کنید، عبارت را عوض کنید یا مدت مکث (0.5 تا 3 ثانیه) را تنظیم کنید. دکمه ارسال از روی برچسبش پیدا می‌شود، پس ممکن است در بعضی اپ‌ها کار نکند. خط **Last event** در صفحه Other apps نتیجه را نشان می‌دهد.

## تنظیمات

| بخش | چه چیزی تنظیم می‌شود |
|---|---|
| Send by voice | عبارت ارسال و مدت مکث |
| Keep it working | میان‌بر باتری، دسترس‌پذیری و مجوزها |
| Recognition | دقت، هسته‌های پردازنده، کلمات خاص |
| Microphone | منبع صدا، تقویت، حذف نویز، توقف خودکار |
| Text | فرمان‌ها، علائم، حروف و اعداد فارسی، جایگزینی‌ها |
| Recording | صدای گوشی، لرزش، کپی خودکار، ذخیره |
| Other apps | روشن و خاموش، اندازه و شفافیت میکروفون شناور |
| Look | تم، رنگ، اندازه و فاصله خطوط |
| Data | حذف متن‌های اخیر و بازنشانی تنظیمات |

## حریم خصوصی

تشخیص گفتار کاملاً آفلاین است. مجوزهای اپ: میکروفون و اینترنت (فقط دانلود مدل). سرویس دسترس‌پذیری فقط برای تایپ و ارسال در اپ‌های دیگر است.

## ساخت از سورس

در Termux روی گوشی (خروجی در Downloads):

</div>

```sh
curl -fsSL https://raw.githubusercontent.com/iMaBoLi/VoxLy/main/scripts/termux-build.sh | bash
```

<div dir="rtl">

در ویندوز: روی `build-windows.cmd` دوبار کلیک کنید و **Build APK** را بزنید (خروجی روی Desktop).

در سیستم‌های دیگر (JDK 17، Android SDK 35، NDK 27.2.12479018، Rust 1.85 به بالا):

</div>

```sh
rustup target add aarch64-linux-android
cargo install cargo-ndk
./gradlew assembleRelease
```

<div dir="rtl">

خروجی: `app/build/outputs/apk/release/app-release.apk`

## مجوز

GPL-3.0 (فایل [LICENSE](LICENSE)). کتابخانه [tinyasr](https://github.com/dkaraush/tinyasr) با همین مجوز در `native/tinyasr/` است. فونت Vazirmatn با [SIL OFL](docs/OFL-Vazirmatn.txt).

</div>
