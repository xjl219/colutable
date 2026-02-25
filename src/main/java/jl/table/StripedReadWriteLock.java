package jl.table;

import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/*
final class StripedReadWriteLock {
        private final ReentrantReadWriteLock[] locks;
        StripedReadWriteLock(int stripes) {
            locks = new ReentrantReadWriteLock[stripes];
            for (int i = 0; i < stripes; i++) locks[i] = new ReentrantReadWriteLock(false);
        }
        ReentrantReadWriteLock lockFor(int colIdx) { return locks[colIdx % locks.length]; }
        Lock readLock(int colIdx) { return lockFor(colIdx).readLock(); }
        Lock writeLock(int colIdx) { return lockFor(colIdx).writeLock(); }
    }
*/

// ─────────────────────────── 分段锁 ───────────────────────────
public final class StripedReadWriteLock {
    private final ReentrantReadWriteLock[] locks;

    StripedReadWriteLock(int stripes) {
        locks = new ReentrantReadWriteLock[stripes];
        for (int i = 0; i < stripes; i++) locks[i] = new ReentrantReadWriteLock(false);
    }

    ReentrantReadWriteLock lockFor(int colIdx) { return locks[colIdx % locks.length]; }
    Lock readLock (int colIdx) { return lockFor(colIdx).readLock(); }
    Lock writeLock(int colIdx) { return lockFor(colIdx).writeLock(); }

    void lockAllWrite() {
        for (ReentrantReadWriteLock l : locks) l.writeLock().lock();
    }
    void unlockAllWrite() {
        for (int i = locks.length - 1; i >= 0; i--) locks[i].writeLock().unlock();
    }
}
