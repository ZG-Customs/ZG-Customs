package hr.fer.zgcustoms.subscriptions;

public class StripeApiException extends RuntimeException {
    private final int statusCode;

    public StripeApiException(String message, int statusCode, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    public StripeApiException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
