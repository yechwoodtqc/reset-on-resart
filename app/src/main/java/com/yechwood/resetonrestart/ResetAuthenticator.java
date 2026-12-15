package com.yechwood.resetonrestart;

import android.accounts.AbstractAccountAuthenticator;
import android.accounts.Account;
import android.accounts.AccountAuthenticatorResponse;
import android.accounts.NetworkErrorException;
import android.content.Context;
import android.os.Bundle;

public class ResetAuthenticator extends AbstractAccountAuthenticator {
    public ResetAuthenticator(Context context) { super(context); }

    private Bundle unsupported() {
        Bundle result = new Bundle();
        result.putInt(AccountManagerError.KEY_ERROR_CODE, AccountManagerError.ERROR_UNSUPPORTED);
        result.putString(AccountManagerError.KEY_ERROR_MESSAGE, "This local sync account has no sign-in flow.");
        return result;
    }

    @Override public Bundle addAccount(AccountAuthenticatorResponse response, String accountType,
            String authTokenType, String[] requiredFeatures, Bundle options) { return unsupported(); }
    @Override public Bundle confirmCredentials(AccountAuthenticatorResponse response, Account account,
            Bundle options) { return unsupported(); }
    @Override public Bundle editProperties(AccountAuthenticatorResponse response, String accountType) {
        return unsupported();
    }
    @Override public Bundle getAuthToken(AccountAuthenticatorResponse response, Account account,
            String authTokenType, Bundle options) { return unsupported(); }
    @Override public String getAuthTokenLabel(String authTokenType) { return "Not used"; }
    @Override public Bundle updateCredentials(AccountAuthenticatorResponse response, Account account,
            String authTokenType, Bundle options) { return unsupported(); }
    @Override public Bundle hasFeatures(AccountAuthenticatorResponse response, Account account,
            String[] features) {
        Bundle result = new Bundle();
        result.putBoolean(AccountManagerError.KEY_BOOLEAN_RESULT, false);
        return result;
    }

    private static final class AccountManagerError {
        static final String KEY_ERROR_CODE = "errorCode";
        static final String KEY_ERROR_MESSAGE = "errorMessage";
        static final String KEY_BOOLEAN_RESULT = "booleanResult";
        static final int ERROR_UNSUPPORTED = 6;
    }
}
