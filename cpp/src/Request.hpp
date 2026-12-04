#pragma once

namespace bilet {

class Venue;

/** Bir kullanıcının salona gönderdiği istek. Alt sınıflar ne yapılacağını belirler. */
class Request {
public:
    enum class Type {
        RESERVATION,
        CANCELLATION
    };

    static char typeCode(Type t) {
        return t == Type::RESERVATION ? 'R' : 'I';
    }

    virtual ~Request() = default;

    /** İsteği çalıştırır; işlem başarılıysa true döner. */
    virtual bool execute(Venue& venue) const = 0;
    virtual Type type() const = 0;

    int id() const { return id_; }
    int targetSeat() const { return targetSeat_; }
    int delayMs() const { return delayMs_; }

protected:
    Request(int id, int targetSeat, int delayMs);

    /** Veritabanı gecikmesi: kilit dışında, bloklayan sleep. */
    void simulateDbLatency() const;

private:
    int id_;
    int targetSeat_;
    int delayMs_;
};

} // namespace bilet
