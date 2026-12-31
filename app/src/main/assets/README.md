# مجلد نماذج التعلم الآلي المحلية (assets)

ضع ملف نموذج **MobileFaceNet** هنا بالاسم الدقيق:

```
app/src/main/assets/mobilefacenet.tflite
```

## مواصفات النموذج المدعومة
- **المدخل (Input Tensor):** `[1, 112, 112, 3]` من نوع `Float32`
- **التطبيع (Normalization):** `(pixel - 127.5f) / 128.0f`
- **المخرج (Output Tensor):** `[1, 192]` من نوع `Float32` (يُطبّع تلقائياً بمعيار L2 داخل `FaceEmbeddingExtractor`)
- **المقارنة:** التشابه الجيبي (Cosine Similarity) بعتبة `0.75f`

ملاحظة: تم ضبط `androidResources { noCompress += "tflite" }` داخل `app/build.gradle.kts` حتى يتم تحميل النموذج مباشرةً عبر Memory Mapping دون ضغط.
