#include <jni.h>
#include <string>
#include <vector>
#include <cstdint>
#include <exception>
#include "MultiFormatWriter.h"
#include "BitMatrix.h"
#include "BarcodeFormat.h"

extern "C"
JNIEXPORT jbyteArray JNICALL
Java_com_arvin_qrstudio_NativeQr_encode(JNIEnv* env, jobject, jstring input, jint size) {
    if (input == nullptr || size < 128 || size > 2048) {
        jclass error = env->FindClass("java/lang/IllegalArgumentException");
        env->ThrowNew(error, "Invalid QR input or image size");
        return nullptr;
    }
    const jchar* chars = env->GetStringChars(input, nullptr);
    if (chars == nullptr) return nullptr;
    const jsize length = env->GetStringLength(input);
    std::wstring payload;
    payload.reserve(static_cast<size_t>(length));
    for (jsize i = 0; i < length; ++i) {
        uint32_t codePoint = chars[i];
        if (codePoint >= 0xD800 && codePoint <= 0xDBFF && i + 1 < length) {
            const uint32_t low = chars[i + 1];
            if (low >= 0xDC00 && low <= 0xDFFF) {
                codePoint = 0x10000 + ((codePoint - 0xD800) << 10) + (low - 0xDC00);
                ++i;
            }
        }
        payload.push_back(static_cast<wchar_t>(codePoint));
    }
    env->ReleaseStringChars(input, chars);

    try {
        ZXing::MultiFormatWriter writer(ZXing::BarcodeFormat::QRCode);
        writer.setMargin(4).setEccLevel(2);
        ZXing::BitMatrix matrix = writer.encode(payload, size, size);
        const int width = matrix.width();
        const int height = matrix.height();
        std::vector<jbyte> pixels(static_cast<size_t>(width) * height);
        for (int y = 0; y < height; ++y) {
            for (int x = 0; x < width; ++x) {
                pixels[static_cast<size_t>(y) * width + x] = matrix.get(x, y) ? 1 : 0;
            }
        }
        jbyteArray result = env->NewByteArray(static_cast<jsize>(pixels.size()));
        if (result != nullptr) env->SetByteArrayRegion(result, 0, static_cast<jsize>(pixels.size()), pixels.data());
        return result;
    } catch (const std::exception& e) {
        jclass error = env->FindClass("java/lang/IllegalArgumentException");
        env->ThrowNew(error, e.what());
        return nullptr;
    }
}
