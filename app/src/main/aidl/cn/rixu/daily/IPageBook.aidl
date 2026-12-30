package cn.rixu.daily;
import android.graphics.Bitmap;

interface IPageBook {
    int count();
    Bitmap page(int index, int requestedWidth);
    String words(int index);
    void close();
}
