package com.haoze.diting.vpn;

public final class VpnPlanNative {
    private static int checks;

    public static void main(String[] args) {
        System.load(args.length > 0 ? args[0] : "diting_vpn_config_core");
        VpnPlanNative native_ = new VpnPlanNative();

        String normal = native_.routePlan(
            false, "", "", true, false, "", "com.self", "com.proxy", false
        );
        check(normal.contains("\"enableIpv6\":false"), "normal ipv6 off");
        check(normal.contains("\"mtu\":1400"), "normal mtu");
        check(normal.contains("\"address\":\"10.0.0.2\",\"prefix\":30"), "normal address");
        check(normal.contains("\"address\":\"1.0.0.0\",\"prefix\":8"), "bypass lan route");
        check(normal.contains("\"address\":\"10.0.0.1\",\"prefix\":32"), "dns route");
        check(normal.contains("\"excludedPackages\":[\"com.self\",\"com.proxy\"]"), "excluded union");

        String express = native_.routePlan(
            true, "0.0.0.0/0", "", false, true, "", "com.self", "", false
        );
        check(express.contains("\"enableIpv6\":true"), "express ipv6 on");
        check(express.contains("\"address\":\"fd00:abcd::2\",\"prefix\":64"), "express v6 address");
        check(express.contains("\"address\":\"::\",\"prefix\":0"), "express v6 default route");
        check(!express.contains("\"address\":\"0.0.0.0\",\"prefix\":0"), "no default v4 route");

        String defaults = native_.startDefaults();
        check(defaults.contains("\"bypassLan\":true"), "default bypass lan");
        check(defaults.contains("\"ipv6Mode\":\"ipv4\""), "default ipv6");
        check(defaults.contains("SOCKS5"), "default proxy document");

        System.out.println("vpn-plan smoke ok: " + checks + " checks");
    }

    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        checks++;
    }

    native String routePlan(
        boolean tunnelIpv6,
        String routeAddress,
        String routeExcludeAddress,
        boolean bypassPrivate,
        boolean clat,
        String excluded,
        String selfPackage,
        String proxyPackage,
        boolean dnsOnly
    );
    native String startDefaults();
}
