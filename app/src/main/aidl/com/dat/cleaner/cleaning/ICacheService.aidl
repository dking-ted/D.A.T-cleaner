package com.dat.cleaner.cleaning;

interface ICacheService {
    // Shizuku reserves this number for shutting the service down.
    void destroy() = 16777114;

    int trimCaches() = 1;
}
