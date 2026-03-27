#include <jni.h>
#include <android/log.h>
#include <fcntl.h>
#include <unistd.h>
#include <string.h>
#include <errno.h>
#include <stdio.h>
#include <linux/uinput.h>
#include <linux/input.h>

#define TAG "uinput_helper"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static void emit(int fd, int type, int code, int value) {
    struct input_event ev = {};
    ev.type = type;
    ev.code = code;
    ev.value = value;
    write(fd, &ev, sizeof(ev));
}

static void sync_events(int fd) {
    emit(fd, EV_SYN, SYN_REPORT, 0);
}

extern "C" {

JNIEXPORT jint JNICALL
Java_com_example_androidshine_input_UinputDevice_nativeOpenUinput(JNIEnv *env, jobject thiz) {
    int fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK);
    if (fd < 0) {
        LOGE("Failed to open /dev/uinput: %s", strerror(errno));
    }
    return fd;
}

JNIEXPORT void JNICALL
Java_com_example_androidshine_input_UinputDevice_nativeCloseUinput(JNIEnv *env, jobject thiz, jint fd) {
    if (fd >= 0) close(fd);
}

JNIEXPORT jint JNICALL
Java_com_example_androidshine_input_UinputDevice_nativeCreateGamepad(JNIEnv *env, jobject thiz, jint fd) {
    // Enable event types
    ioctl(fd, UI_SET_EVBIT, EV_KEY);
    ioctl(fd, UI_SET_EVBIT, EV_ABS);
    ioctl(fd, UI_SET_EVBIT, EV_REL);
    ioctl(fd, UI_SET_EVBIT, EV_SYN);
    ioctl(fd, UI_SET_RELBIT, REL_X);
    ioctl(fd, UI_SET_RELBIT, REL_Y);

    // Keyboard keys
    for (int k = KEY_ESC; k <= KEY_KPDOT; k++) ioctl(fd, UI_SET_KEYBIT, k);
    ioctl(fd, UI_SET_KEYBIT, KEY_LEFTMETA);
    ioctl(fd, UI_SET_KEYBIT, KEY_RIGHTMETA);
    ioctl(fd, UI_SET_KEYBIT, KEY_RIGHTCTRL);
    ioctl(fd, UI_SET_KEYBIT, KEY_RIGHTSHIFT);
    ioctl(fd, UI_SET_KEYBIT, KEY_RIGHTALT);
    ioctl(fd, UI_SET_KEYBIT, KEY_SCROLLLOCK);
    ioctl(fd, UI_SET_KEYBIT, KEY_NUMLOCK);
    ioctl(fd, UI_SET_KEYBIT, KEY_SYSRQ);
    ioctl(fd, UI_SET_KEYBIT, KEY_F1);
    ioctl(fd, UI_SET_KEYBIT, KEY_F2);
    ioctl(fd, UI_SET_KEYBIT, KEY_F3);
    ioctl(fd, UI_SET_KEYBIT, KEY_F4);
    ioctl(fd, UI_SET_KEYBIT, KEY_F5);
    ioctl(fd, UI_SET_KEYBIT, KEY_F6);
    ioctl(fd, UI_SET_KEYBIT, KEY_F7);
    ioctl(fd, UI_SET_KEYBIT, KEY_F8);
    ioctl(fd, UI_SET_KEYBIT, KEY_F9);
    ioctl(fd, UI_SET_KEYBIT, KEY_F10);
    ioctl(fd, UI_SET_KEYBIT, KEY_F11);
    ioctl(fd, UI_SET_KEYBIT, KEY_F12);

    // Mouse buttons
    ioctl(fd, UI_SET_KEYBIT, BTN_LEFT);
    ioctl(fd, UI_SET_KEYBIT, BTN_RIGHT);
    ioctl(fd, UI_SET_KEYBIT, BTN_MIDDLE);
    ioctl(fd, UI_SET_KEYBIT, BTN_A);
    ioctl(fd, UI_SET_KEYBIT, BTN_B);
    ioctl(fd, UI_SET_KEYBIT, BTN_X);
    ioctl(fd, UI_SET_KEYBIT, BTN_Y);
    ioctl(fd, UI_SET_KEYBIT, BTN_TL);   // LB
    ioctl(fd, UI_SET_KEYBIT, BTN_TR);   // RB
    ioctl(fd, UI_SET_KEYBIT, BTN_SELECT);
    ioctl(fd, UI_SET_KEYBIT, BTN_START);
    ioctl(fd, UI_SET_KEYBIT, BTN_THUMBL);  // LS
    ioctl(fd, UI_SET_KEYBIT, BTN_THUMBR);  // RS
    ioctl(fd, UI_SET_KEYBIT, BTN_DPAD_UP);
    ioctl(fd, UI_SET_KEYBIT, BTN_DPAD_DOWN);
    ioctl(fd, UI_SET_KEYBIT, BTN_DPAD_LEFT);
    ioctl(fd, UI_SET_KEYBIT, BTN_DPAD_RIGHT);

    // Touch (multi-touch type B)
    ioctl(fd, UI_SET_EVBIT, EV_ABS);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_SLOT);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_TRACKING_ID);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_POSITION_X);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_POSITION_Y);
    ioctl(fd, UI_SET_KEYBIT, BTN_TOUCH);

    // Analog axes
    ioctl(fd, UI_SET_ABSBIT, ABS_X);
    ioctl(fd, UI_SET_ABSBIT, ABS_Y);
    ioctl(fd, UI_SET_ABSBIT, ABS_RX);
    ioctl(fd, UI_SET_ABSBIT, ABS_RY);
    ioctl(fd, UI_SET_ABSBIT, ABS_Z);   // left trigger
    ioctl(fd, UI_SET_ABSBIT, ABS_RZ);  // right trigger

    struct uinput_user_dev uidev = {};
    snprintf(uidev.name, UINPUT_MAX_NAME_SIZE, "AndroidSunshine Gamepad");
    uidev.id.bustype = BUS_USB;
    uidev.id.vendor  = 0x045e;  // Microsoft
    uidev.id.product = 0x028e;  // Xbox 360 controller
    uidev.id.version = 1;

    // Axis ranges
    uidev.absmin[ABS_X]  = -32768; uidev.absmax[ABS_X]  = 32767;
    uidev.absmin[ABS_Y]  = -32768; uidev.absmax[ABS_Y]  = 32767;
    uidev.absmin[ABS_RX] = -32768; uidev.absmax[ABS_RX] = 32767;
    uidev.absmin[ABS_RY] = -32768; uidev.absmax[ABS_RY] = 32767;
    uidev.absmin[ABS_Z]  = 0;      uidev.absmax[ABS_Z]  = 255;
    uidev.absmin[ABS_RZ] = 0;      uidev.absmax[ABS_RZ] = 255;
    // Touch axes (normalized 0..65535 from Moonlight)
    uidev.absmin[ABS_MT_SLOT]        = 0;      uidev.absmax[ABS_MT_SLOT]        = 9;
    uidev.absmin[ABS_MT_TRACKING_ID] = -1;     uidev.absmax[ABS_MT_TRACKING_ID] = 65535;
    uidev.absmin[ABS_MT_POSITION_X]  = 0;      uidev.absmax[ABS_MT_POSITION_X]  = 65535;
    uidev.absmin[ABS_MT_POSITION_Y]  = 0;      uidev.absmax[ABS_MT_POSITION_Y]  = 65535;

    if (write(fd, &uidev, sizeof(uidev)) < 0) {
        LOGE("Failed to write uinput_user_dev");
        return -1;
    }

    if (ioctl(fd, UI_DEV_CREATE) < 0) {
        LOGE("UI_DEV_CREATE failed: %s", strerror(errno));
        return -1;
    }

    LOGI("Virtual gamepad created");
    return 0;
}

JNIEXPORT void JNICALL
Java_com_example_androidshine_input_UinputDevice_nativeDestroyGamepad(JNIEnv *env, jobject thiz, jint fd) {
    ioctl(fd, UI_DEV_DESTROY);
}

// Moonlight button flags -> Linux BTN_ codes
static void send_buttons(int fd, int flags) {
    emit(fd, EV_KEY, BTN_DPAD_UP,    (flags & 0x0001) ? 1 : 0);
    emit(fd, EV_KEY, BTN_DPAD_DOWN,  (flags & 0x0002) ? 1 : 0);
    emit(fd, EV_KEY, BTN_DPAD_LEFT,  (flags & 0x0004) ? 1 : 0);
    emit(fd, EV_KEY, BTN_DPAD_RIGHT, (flags & 0x0008) ? 1 : 0);
    emit(fd, EV_KEY, BTN_START,      (flags & 0x0010) ? 1 : 0);
    emit(fd, EV_KEY, BTN_SELECT,     (flags & 0x0020) ? 1 : 0);
    emit(fd, EV_KEY, BTN_THUMBL,     (flags & 0x0040) ? 1 : 0);
    emit(fd, EV_KEY, BTN_THUMBR,     (flags & 0x0080) ? 1 : 0);
    emit(fd, EV_KEY, BTN_TL,         (flags & 0x0100) ? 1 : 0);
    emit(fd, EV_KEY, BTN_TR,         (flags & 0x0200) ? 1 : 0);
    emit(fd, EV_KEY, BTN_A,          (flags & 0x1000) ? 1 : 0);
    emit(fd, EV_KEY, BTN_B,          (flags & 0x2000) ? 1 : 0);
    emit(fd, EV_KEY, BTN_X,          (flags & 0x4000) ? 1 : 0);
    emit(fd, EV_KEY, BTN_Y,          (flags & 0x8000) ? 1 : 0);
}

JNIEXPORT void JNICALL
Java_com_example_androidshine_input_UinputDevice_nativeSendControllerState(
        JNIEnv *env, jobject thiz, jint fd,
        jint buttonFlags,
        jint leftTrigger, jint rightTrigger,
        jint leftStickX, jint leftStickY,
        jint rightStickX, jint rightStickY) {

    send_buttons(fd, buttonFlags);
    emit(fd, EV_ABS, ABS_Z,  leftTrigger);
    emit(fd, EV_ABS, ABS_RZ, rightTrigger);
    emit(fd, EV_ABS, ABS_X,  leftStickX);
    emit(fd, EV_ABS, ABS_Y,  -leftStickY);   // Linux Y-axis is inverted vs Moonlight
    emit(fd, EV_ABS, ABS_RX, rightStickX);
    emit(fd, EV_ABS, ABS_RY, -rightStickY);  // Linux Y-axis is inverted vs Moonlight
    sync_events(fd);
}

JNIEXPORT void JNICALL
Java_com_example_androidshine_input_UinputDevice_nativeSendMouseMove(
        JNIEnv *env, jobject thiz, jint fd, jint deltaX, jint deltaY) {
    emit(fd, EV_REL, REL_X, deltaX);
    emit(fd, EV_REL, REL_Y, deltaY);
    sync_events(fd);
}

JNIEXPORT void JNICALL
Java_com_example_androidshine_input_UinputDevice_nativeSendMouseButton(
        JNIEnv *env, jobject thiz, jint fd, jint button, jint down) {
    int btn = (button == 1) ? BTN_LEFT : (button == 2) ? BTN_RIGHT : BTN_MIDDLE;
    emit(fd, EV_KEY, btn, down);
    sync_events(fd);
}

// Windows Virtual Key -> Linux KEY_ translation
// Only the keys Moonlight actually sends; unmapped keys return 0 (ignored)
static int vk_to_linux(int vk) {
    switch (vk) {
        case 0x08: return KEY_BACKSPACE;
        case 0x09: return KEY_TAB;
        case 0x0D: return KEY_ENTER;
        case 0x10: return KEY_LEFTSHIFT;
        case 0x11: return KEY_LEFTCTRL;
        case 0x12: return KEY_LEFTALT;
        case 0x13: return KEY_PAUSE;
        case 0x14: return KEY_CAPSLOCK;
        case 0x1B: return KEY_ESC;
        case 0x20: return KEY_SPACE;
        case 0x21: return KEY_PAGEUP;
        case 0x22: return KEY_PAGEDOWN;
        case 0x23: return KEY_END;
        case 0x24: return KEY_HOME;
        case 0x25: return KEY_LEFT;
        case 0x26: return KEY_UP;
        case 0x27: return KEY_RIGHT;
        case 0x28: return KEY_DOWN;
        case 0x2C: return KEY_SYSRQ;
        case 0x2D: return KEY_INSERT;
        case 0x2E: return KEY_DELETE;
        // 0-9
        case 0x30: return KEY_0;
        case 0x31: return KEY_1;
        case 0x32: return KEY_2;
        case 0x33: return KEY_3;
        case 0x34: return KEY_4;
        case 0x35: return KEY_5;
        case 0x36: return KEY_6;
        case 0x37: return KEY_7;
        case 0x38: return KEY_8;
        case 0x39: return KEY_9;
        // A-Z
        case 0x41: return KEY_A;
        case 0x42: return KEY_B;
        case 0x43: return KEY_C;
        case 0x44: return KEY_D;
        case 0x45: return KEY_E;
        case 0x46: return KEY_F;
        case 0x47: return KEY_G;
        case 0x48: return KEY_H;
        case 0x49: return KEY_I;
        case 0x4A: return KEY_J;
        case 0x4B: return KEY_K;
        case 0x4C: return KEY_L;
        case 0x4D: return KEY_M;
        case 0x4E: return KEY_N;
        case 0x4F: return KEY_O;
        case 0x50: return KEY_P;
        case 0x51: return KEY_Q;
        case 0x52: return KEY_R;
        case 0x53: return KEY_S;
        case 0x54: return KEY_T;
        case 0x55: return KEY_U;
        case 0x56: return KEY_V;
        case 0x57: return KEY_W;
        case 0x58: return KEY_X;
        case 0x59: return KEY_Y;
        case 0x5A: return KEY_Z;
        case 0x5B: return KEY_LEFTMETA;
        case 0x5C: return KEY_RIGHTMETA;
        // Numpad
        case 0x60: return KEY_KP0;
        case 0x61: return KEY_KP1;
        case 0x62: return KEY_KP2;
        case 0x63: return KEY_KP3;
        case 0x64: return KEY_KP4;
        case 0x65: return KEY_KP5;
        case 0x66: return KEY_KP6;
        case 0x67: return KEY_KP7;
        case 0x68: return KEY_KP8;
        case 0x69: return KEY_KP9;
        case 0x6A: return KEY_KPASTERISK;
        case 0x6B: return KEY_KPPLUS;
        case 0x6D: return KEY_KPMINUS;
        case 0x6E: return KEY_KPDOT;
        case 0x6F: return KEY_KPSLASH;
        // F keys
        case 0x70: return KEY_F1;
        case 0x71: return KEY_F2;
        case 0x72: return KEY_F3;
        case 0x73: return KEY_F4;
        case 0x74: return KEY_F5;
        case 0x75: return KEY_F6;
        case 0x76: return KEY_F7;
        case 0x77: return KEY_F8;
        case 0x78: return KEY_F9;
        case 0x79: return KEY_F10;
        case 0x7A: return KEY_F11;
        case 0x7B: return KEY_F12;
        case 0x90: return KEY_NUMLOCK;
        case 0x91: return KEY_SCROLLLOCK;
        case 0xA0: return KEY_LEFTSHIFT;
        case 0xA1: return KEY_RIGHTSHIFT;
        case 0xA2: return KEY_LEFTCTRL;
        case 0xA3: return KEY_RIGHTCTRL;
        case 0xA4: return KEY_LEFTALT;
        case 0xA5: return KEY_RIGHTALT;
        case 0xBA: return KEY_SEMICOLON;
        case 0xBB: return KEY_EQUAL;
        case 0xBC: return KEY_COMMA;
        case 0xBD: return KEY_MINUS;
        case 0xBE: return KEY_DOT;
        case 0xBF: return KEY_SLASH;
        case 0xC0: return KEY_GRAVE;
        case 0xDB: return KEY_LEFTBRACE;
        case 0xDC: return KEY_BACKSLASH;
        case 0xDD: return KEY_RIGHTBRACE;
        case 0xDE: return KEY_APOSTROPHE;
        default:   return 0;
    }
}

JNIEXPORT void JNICALL
Java_com_example_androidshine_input_UinputDevice_nativeSendKey(
        JNIEnv *env, jobject thiz, jint fd, jint vkCode, jint down) {
    int linuxKey = vk_to_linux(vkCode);
    if (linuxKey == 0) {
        LOGI("Unmapped VK 0x%02X, ignoring", vkCode);
        return;
    }
    emit(fd, EV_KEY, linuxKey, down);
    sync_events(fd);
}

JNIEXPORT void JNICALL
Java_com_example_androidshine_input_UinputDevice_nativeSendTouch(
        JNIEnv *env, jobject thiz, jint fd, jint slot, jint trackingId, jint x, jint y) {
    emit(fd, EV_ABS, ABS_MT_SLOT, slot);
    emit(fd, EV_ABS, ABS_MT_TRACKING_ID, trackingId);  // -1 = finger up
    if (trackingId >= 0) {
        emit(fd, EV_ABS, ABS_MT_POSITION_X, x);
        emit(fd, EV_ABS, ABS_MT_POSITION_Y, y);
        emit(fd, EV_KEY, BTN_TOUCH, 1);
    } else {
        emit(fd, EV_KEY, BTN_TOUCH, 0);
    }
    sync_events(fd);
}

} // extern "C"
