package com.yechwood.resetonrestart;

interface IResetPolicyService {
    void requestWipe(int flags, String source);
}
