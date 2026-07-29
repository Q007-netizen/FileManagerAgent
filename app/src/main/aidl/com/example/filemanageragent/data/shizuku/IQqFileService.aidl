package com.example.filemanageragent.data.shizuku;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;

interface IQqFileService {
    void destroy() = 16777114;
    String findReadableRoot() = 1;
    List<Bundle> listChildren(String relativeDirectory, int offset, int limit) = 2;
    Bundle stat(String relativePath) = 3;
    ParcelFileDescriptor openRead(String relativePath) = 4;
    ParcelFileDescriptor openWrite(String relativePath) = 5;
    String rename(String relativePath, String newName) = 6;
    boolean delete(String relativePath) = 7;
    long getDirectoryRevision() = 8;
}
