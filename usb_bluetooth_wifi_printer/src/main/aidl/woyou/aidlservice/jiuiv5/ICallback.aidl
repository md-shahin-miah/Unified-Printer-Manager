// Sunmi public callback interface. Package and method names are fixed by Sunmi —
// changing them breaks AIDL marshalling against their service.
package woyou.aidlservice.jiuiv5;

interface ICallback {
    void onRunResult(boolean isSuccess);
    void onReturnString(String result);
    void onRaiseException(int code, String msg);
    void onPrintResult(int code, String msg);
}
