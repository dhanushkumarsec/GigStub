package com.gigstub.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "gigstub")
public class GigStubProperties {

    private Jwt jwt = new Jwt();
    private Qr qr = new Qr();
    private Booking booking = new Booking();
    private RateLimit rateLimit = new RateLimit();

    public static class Jwt {
        private String secret;
        private long expirationMs = 86_400_000L;

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public long getExpirationMs() {
            return expirationMs;
        }

        public void setExpirationMs(long expirationMs) {
            this.expirationMs = expirationMs;
        }
    }

    public static class Qr {
        private String signingSecret;

        public String getSigningSecret() {
            return signingSecret;
        }

        public void setSigningSecret(String signingSecret) {
            this.signingSecret = signingSecret;
        }
    }

    public static class Booking {
        private long holdTtlSeconds = 300;
        private int maxSeatsPerHold = 6;
        private long pendingTimeoutSeconds = 120;

        public long getHoldTtlSeconds() {
            return holdTtlSeconds;
        }

        public void setHoldTtlSeconds(long holdTtlSeconds) {
            this.holdTtlSeconds = holdTtlSeconds;
        }

        public int getMaxSeatsPerHold() {
            return maxSeatsPerHold;
        }

        public void setMaxSeatsPerHold(int maxSeatsPerHold) {
            this.maxSeatsPerHold = maxSeatsPerHold;
        }

        public long getPendingTimeoutSeconds() {
            return pendingTimeoutSeconds;
        }

        public void setPendingTimeoutSeconds(long pendingTimeoutSeconds) {
            this.pendingTimeoutSeconds = pendingTimeoutSeconds;
        }
    }

    public static class RateLimit {
        private int holdPerMin = 30;
        private int bookPerMin = 10;

        public int getHoldPerMin() {
            return holdPerMin;
        }

        public void setHoldPerMin(int holdPerMin) {
            this.holdPerMin = holdPerMin;
        }

        public int getBookPerMin() {
            return bookPerMin;
        }

        public void setBookPerMin(int bookPerMin) {
            this.bookPerMin = bookPerMin;
        }
    }

    public Jwt getJwt() {
        return jwt;
    }

    public void setJwt(Jwt jwt) {
        this.jwt = jwt;
    }

    public Qr getQr() {
        return qr;
    }

    public void setQr(Qr qr) {
        this.qr = qr;
    }

    public Booking getBooking() {
        return booking;
    }

    public void setBooking(Booking booking) {
        this.booking = booking;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public void setRateLimit(RateLimit rateLimit) {
        this.rateLimit = rateLimit;
    }
}
