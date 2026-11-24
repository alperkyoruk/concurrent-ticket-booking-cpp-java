package tr.edu.ytu.bilet;

import java.util.concurrent.locks.ReentrantLock;

/** Tek bir koltuk. Her koltuğun kendi kilidi var (global kilit yok). */
public final class Koltuk {

    private final int numara;
    private final ReentrantLock kilit = new ReentrantLock();
    private boolean satildi; // yalnızca kilit tutulurken değişir

    public Koltuk(int numara) {
        this.numara = numara;
    }

    public boolean satmayiDene() {
        kilit.lock();
        try {
            if (satildi) return false;
            satildi = true;
            return true;
        } finally {
            kilit.unlock();
        }
    }

    public boolean iptalEtmeyiDene() {
        kilit.lock();
        try {
            if (!satildi) return false;
            satildi = false;
            return true;
        } finally {
            kilit.unlock();
        }
    }

    public boolean satildiMi() {
        kilit.lock();
        try {
            return satildi;
        } finally {
            kilit.unlock();
        }
    }

    public int numara() { return numara; }
}
