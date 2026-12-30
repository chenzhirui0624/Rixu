package cn.rixu.daily;
import android.os.ParcelFileDescriptor;
import cn.rixu.daily.IPageBook;

interface IPageHost {
    IPageBook open(in ParcelFileDescriptor source);
}
