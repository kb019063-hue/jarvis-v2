package android.view;

/** No real surface exists headlessly, so isValid is always false. */
public class Surface {
    public boolean isValid() { return false; }
    public void release() { }
}
