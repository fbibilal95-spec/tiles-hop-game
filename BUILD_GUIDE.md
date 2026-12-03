# دليل بناء وتصدير تطبيق نبض النيون (NeonPulse)

## 1. المتطلبات الأساسية للبناء المحلي
- **Java JDK 21** (مثل Temurin 21)
- **Android SDK** مع تثبيت `Android 16 (API 36 / 36.1)` و `Build-Tools 36.0.0` وتعيين متغير البيئة `ANDROID_SDK_ROOT`
- **Gradle 9.3.1** (أو فتح المشروع مباشرة في أحدث إصدار من **Android Studio**)

---

## 2. البناء محلياً عبر سطر الأوامر (Terminal)

### أ) إنشاء مفتاح التطوير `debug.keystore` (مرة واحدة فقط عند أول استنساخ)
بما أن ملف `debug.keystore` مستبعد من Git للأمان، قم بإنشائه في المجلد الرئيسي للمشروع:
```bash
keytool -genkey -v \
  -keystore debug.keystore \
  -storepass android \
  -alias androiddebugkey \
  -keypass android \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"
```

### ب) بناء وتصدير ملف Debug APK جاهز للتثبيت
```bash
gradle buildDebugApk
```
ستجد الملف النهائي مُصدَّراً في المسار:
- `app/build/outputs/dist/NeonPulse-v1.0-debug.apk`

### ج) بناء نسخة Release APK أو حزمة Google Play (AAB) موقّعة
عيّن متغيرات مفتاح التوقيع الخاص بك ثم نفّذ المهمة المطلوبة:
```bash
export KEYSTORE_PATH="/path/to/my-upload-key.jks"
export STORE_PASSWORD="your_store_password"
export KEY_PASSWORD="your_key_password"

# لبناء Release APK:
gradle buildReleaseApk

# لبناء حزمة Google Play (AAB):
gradle buildReleaseBundle
```
ستجد الملفات النهائية داخل مجلد `app/build/outputs/dist/`.

---

## 3. البناء التلقائي عبر GitHub Actions
يحتوي المشروع على سير العمل `.github/workflows/build-apk.yml` الذي يعمل تلقائياً عند كل عملية `git push`:
1. يدفع التعديلات إلى GitHub فيتم بناء **Debug APK** تلقائياً.
2. افتح تبويب **Actions** في مستودعك، اختر آخر تشغيل، ثم حمّل الحزمة من قسم **Artifacts** باسم `NeonPulse-Debug-APK`.
3. *(اختياري لبناء Release تلقائياً)*: أضف الأسرار التالية في `Settings > Secrets and variables > Actions`:
   - `RELEASE_KEYSTORE_BASE64` (محتوى ملف `.jks` مشفراً بصيغة Base64)
   - `STORE_PASSWORD`
   - `KEY_PASSWORD`
