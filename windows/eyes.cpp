/* eyes.dll: what can be clicked in a window, as Windows itself knows it (UI Automation). Names and places only, never what stands in a password field.
   A program that does not answer cannot hold her up: every question has a time limit. All places are in the pixels the caller counts in. */
#include <windows.h>
#include <uiautomation.h>
#include <shellapi.h>
#include <propsys.h>
#include <mmdeviceapi.h>
#include <cstdio>
#include <initializer_list>
#include <cwchar>

static IUIAutomation *ask() {
    static IUIAutomation *one = [] {
        IUIAutomation2 *a = nullptr; IUIAutomation *b = nullptr;
        if (SUCCEEDED(CoCreateInstance(__uuidof(CUIAutomation8), nullptr, CLSCTX_INPROC_SERVER, IID_PPV_ARGS(&a)))) { a->put_ConnectionTimeout(700); a->put_TransactionTimeout(1600); return static_cast<IUIAutomation *>(a); }
        CoCreateInstance(__uuidof(CUIAutomation), nullptr, CLSCTX_INPROC_SERVER, IID_PPV_ARGS(&b)); return b;
    }();
    return one;
}
struct Com { HRESULT r = CoInitializeEx(nullptr, COINIT_MULTITHREADED); ~Com() { if (SUCCEEDED(r)) CoUninitialize(); } };

/* Windows tells the places in real pixels; the caller counts in those of the main screen. One pair of rectangles for every screen. */
struct Screen { HMONITOR m; RECT real, seen; };
static Screen screens[16]; static int count;
static BOOL CALLBACK real(HMONITOR m, HDC, LPRECT r, LPARAM) { if (count < 16) { screens[count].m = m; screens[count].real = screens[count].seen = *r; count++; } return TRUE; }
static BOOL CALLBACK seen(HMONITOR m, HDC, LPRECT r, LPARAM) { for (int i = 0; i < count; i++) if (screens[i].m == m) screens[i].seen = *r; return TRUE; }
static void measure() {
    count = 0; DPI_AWARENESS_CONTEXT was = SetThreadDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
    EnumDisplayMonitors(nullptr, nullptr, real, 0); SetThreadDpiAwarenessContext(was); EnumDisplayMonitors(nullptr, nullptr, seen, 0);
}
static POINT turn(POINT p, bool back) {
    for (int i = 0; i < count; i++) {
        const RECT &a = back ? screens[i].seen : screens[i].real, &b = back ? screens[i].real : screens[i].seen;
        if (p.x >= a.left && p.x < a.right && p.y >= a.top && p.y < a.bottom) return {b.left + MulDiv(p.x - a.left, b.right - b.left, a.right - a.left), b.top + MulDiv(p.y - a.top, b.bottom - b.top, a.bottom - a.top)};
    }
    return p;
}

static const wchar_t *kind(CONTROLTYPEID t) {
    switch (t) {
        case UIA_ButtonControlTypeId: case UIA_SplitButtonControlTypeId: return L"button"; case UIA_HyperlinkControlTypeId: return L"link"; case UIA_EditControlTypeId: return L"field";
        case UIA_TabItemControlTypeId: return L"tab"; case UIA_MenuItemControlTypeId: return L"menu"; case UIA_CheckBoxControlTypeId: return L"checkbox"; case UIA_RadioButtonControlTypeId: return L"option";
        case UIA_ComboBoxControlTypeId: return L"list"; case UIA_ListItemControlTypeId: case UIA_DataItemControlTypeId: return L"item"; case UIA_TreeItemControlTypeId: return L"branch"; case UIA_SliderControlTypeId: return L"slider";
        case UIA_TextControlTypeId: return L"text"; default: return L"";
    }
}

/* One line for an element: kind, password (1/0), left, top, right, bottom, name. */
static int line(IUIAutomationElement *e, wchar_t *to, int room) {
    CONTROLTYPEID t = 0; RECT r{}; BOOL secret = FALSE; BSTR n = nullptr;
    e->get_CachedControlType(&t); e->get_CachedBoundingRectangle(&r); e->get_CachedIsPassword(&secret); e->get_CachedName(&n);
    wchar_t name[121]; int k = 0; bool gap = true;
    for (const wchar_t *c = n; c && *c && k < 120; c++) { bool s = *c <= 32 || *c == 0xA0 || *c == 0xFFFC; if (!s) name[k++] = *c; else if (!gap) name[k++] = L' '; gap = s; }
    while (k && name[k - 1] == L' ') k--;
    name[k] = 0; SysFreeString(n);
    POINT a = turn({r.left, r.top}, false), b = turn({r.right - 1, r.bottom - 1}, false);
    int w = swprintf(to, room, L"%ls\t%d\t%ld\t%ld\t%ld\t%ld\t%ls\n", kind(t), secret ? 1 : 0, a.x, a.y, b.x + 1, b.y + 1, name);
    return w > 0 ? w : 0;
}
static IUIAutomationCacheRequest *wanted(IUIAutomation *u) {
    IUIAutomationCacheRequest *c = nullptr; if (FAILED(u->CreateCacheRequest(&c))) return nullptr;
    for (PROPERTYID p : {UIA_ControlTypePropertyId, UIA_BoundingRectanglePropertyId, UIA_IsPasswordPropertyId, UIA_NamePropertyId}) c->AddProperty(p);
    return c;
}
static IUIAutomationCondition *is(IUIAutomation *u, PROPERTYID p, VARIANT v) { IUIAutomationCondition *c = nullptr; u->CreatePropertyCondition(p, v, &c); return c; }

/* Everything that can be used in this window and is to be seen (with words: the text as well). The length of what was written, or -1. */
extern "C" __declspec(dllexport) int __cdecl look(HWND window, int words, wchar_t *to, int room) {
    Com com; IUIAutomation *u = ask(); if (!u || room < 400) return -1;
    measure(); IUIAutomationElement *root = nullptr; if (FAILED(u->ElementFromHandle(window, &root)) || !root) return -1;
    static const int types[] = {UIA_ButtonControlTypeId, UIA_SplitButtonControlTypeId, UIA_HyperlinkControlTypeId, UIA_EditControlTypeId, UIA_TabItemControlTypeId, UIA_MenuItemControlTypeId, UIA_CheckBoxControlTypeId, UIA_RadioButtonControlTypeId, UIA_ComboBoxControlTypeId, UIA_ListItemControlTypeId, UIA_DataItemControlTypeId, UIA_TreeItemControlTypeId, UIA_SliderControlTypeId, UIA_TextControlTypeId};
    IUIAutomationCondition *any = nullptr; int n = sizeof types / sizeof *types - (words ? 0 : 1);
    for (int i = 0; i < n; i++) { VARIANT v; v.vt = VT_I4; v.lVal = types[i]; IUIAutomationCondition *c = is(u, UIA_ControlTypePropertyId, v); if (!any) any = c; else { IUIAutomationCondition *b = nullptr; u->CreateOrCondition(any, c, &b); any->Release(); c->Release(); any = b; } }
    VARIANT no; no.vt = VT_BOOL; no.boolVal = VARIANT_FALSE; IUIAutomationCondition *there = is(u, UIA_IsOffscreenPropertyId, no), *both = nullptr; u->CreateAndCondition(there, any, &both);
    IUIAutomationCacheRequest *c = wanted(u); IUIAutomationElementArray *all = nullptr; int at = -1;
    if (both && c && SUCCEEDED(root->FindAllBuildCache(TreeScope_Descendants, both, c, &all)) && all) {
        int len = 0; all->get_Length(&len); at = 0; to[0] = 0;
        for (int i = 0; i < len && room - at > 300; i++) { IUIAutomationElement *e = nullptr; if (SUCCEEDED(all->GetElement(i, &e)) && e) { at += line(e, to + at, room - at); e->Release(); } }
    }
    for (IUnknown *x : {(IUnknown *) all, (IUnknown *) c, (IUnknown *) both, (IUnknown *) there, (IUnknown *) any, (IUnknown *) root}) if (x) x->Release();
    return at;
}

/* What is at this place, or (x = y = -1) where the keyboard types: one line as above. */
extern "C" __declspec(dllexport) int __cdecl what(int x, int y, int typing, wchar_t *to, int room) {
    Com com; IUIAutomation *u = ask(); if (!u || room < 400) return -1;
    measure(); IUIAutomationCacheRequest *c = wanted(u); IUIAutomationElement *e = nullptr; int n = -1;
    if (c && SUCCEEDED(typing ? u->GetFocusedElementBuildCache(c, &e) : u->ElementFromPointBuildCache(turn({x, y}, true), c, &e)) && e) { n = line(e, to, room); e->Release(); }
    if (c) c->Release();
    return n;
}

/* The name of the first thing of this class in the window ("" when there is none). Chrome and its kin say only on the button of the profile that a window is a private one. */
extern "C" __declspec(dllexport) int __cdecl named(HWND window, const wchar_t *sort, wchar_t *to, int room) {
    Com com; IUIAutomation *u = ask(); IUIAutomationElement *root = nullptr, *e = nullptr; if (!u || room < 1 || FAILED(u->ElementFromHandle(window, &root)) || !root) return -1;
    VARIANT v; v.vt = VT_BSTR; v.bstrVal = SysAllocString(sort); IUIAutomationCondition *c = is(u, UIA_ClassNamePropertyId, v); SysFreeString(v.bstrVal); int n = -1; to[0] = 0;
    if (c && SUCCEEDED(root->FindFirst(TreeScope_Descendants, c, &e))) { n = 0; BSTR b = nullptr; if (e && SUCCEEDED(e->get_CurrentName(&b)) && b) { wcsncpy_s(to, room, b, _TRUNCATE); n = (int) wcslen(to); } SysFreeString(b); }
    for (IUnknown *x : {(IUnknown *) e, (IUnknown *) c, (IUnknown *) root}) if (x) x->Release();
    return n;
}

/* The program a window belongs to as the taskbar knows it ("" when it does not say): a website in its own window has another one than its browser. */
static int text(IPropertyStore *s, const PROPERTYKEY &k, wchar_t *to, int room) { PROPVARIANT v; PropVariantInit(&v); int n = 0; to[0] = 0; if (SUCCEEDED(s->GetValue(k, &v)) && v.vt == VT_LPWSTR && v.pwszVal) { wcsncpy_s(to, room, v.pwszVal, _TRUNCATE); n = (int) wcslen(to); } PropVariantClear(&v); return n; }
extern "C" __declspec(dllexport) int __cdecl belongs(HWND window, wchar_t *to, int room) {
    Com com; IPropertyStore *s = nullptr; if (room < 1 || FAILED(SHGetPropertyStoreForWindow(window, IID_PPV_ARGS(&s)))) return -1;
    static const PROPERTYKEY id = {{0x9F4C2855, 0x9F79, 0x4B39, {0xA8, 0xD0, 0xE1, 0xD4, 0x2D, 0xE1, 0xD5, 0xF3}}, 5}; int n = text(s, id, to, room); s->Release(); return n;
}

/* The microphones (or speakers) that are connected, one a line; before them the one Windows uses by itself. */
extern "C" __declspec(dllexport) int __cdecl sounds(int microphones, wchar_t *to, int room) {
    Com com; IMMDeviceEnumerator *e = nullptr; if (room < 400 || FAILED(CoCreateInstance(__uuidof(MMDeviceEnumerator), nullptr, CLSCTX_ALL, IID_PPV_ARGS(&e)))) return -1;
    static const PROPERTYKEY name = {{0xA45C254E, 0xDF1C, 0x4EFD, {0x80, 0x20, 0x67, 0xD1, 0x46, 0xA8, 0x50, 0xE0}}, 14}; EDataFlow way = microphones ? eCapture : eRender; int at = 0;
    auto line = [&](IMMDevice *d) { IPropertyStore *s = nullptr; if (d && SUCCEEDED(d->OpenPropertyStore(STGM_READ, &s))) { at += text(s, name, to + at, 250); s->Release(); } to[at++] = L'\n'; to[at] = 0; if (d) d->Release(); };
    IMMDevice *usual = nullptr; e->GetDefaultAudioEndpoint(way, eConsole, &usual); line(usual);
    IMMDeviceCollection *all = nullptr; UINT n = 0; if (SUCCEEDED(e->EnumAudioEndpoints(way, DEVICE_STATE_ACTIVE, &all)) && all) { all->GetCount(&n); for (UINT i = 0; i < n && room - at > 260; i++) { IMMDevice *d = nullptr; if (SUCCEEDED(all->Item(i, &d)) && d) line(d); } all->Release(); }
    e->Release(); return at;
}
