package com.haoze.diting.vpn;

public final class VpnDiff {
    public static void main(String[] args) {
        System.load(args[0]);
        VpnPlanNative native_ = new VpnPlanNative();
        String[] routeLists = {
            "",
            "0.0.0.0/0",
            "10.0.0.0/8",
            "10.0.0.0/8\n10.128.0.0/9",
            "2001:db8::/32",
            "::/0",
            "fc00::/7\nfd00:abcd::/64",
            "nonsense\n10.0.0.0/8\n 192.168.0.0/16 ",
            "::ffff:192.0.2.1/128\n2001:db8::192.0.2.1/128",
            "0.0.0.0/0\n::/0",
            "10.0.0.0/8\n\n10.0.0.0/9",
            "255.255.255.255/32\n0.0.0.0/8\n1.2.3.4/32",
            "fe80::/10\nff00::/8\n2001:db8::/32",
            "10.0.0.0/33\n10.0.0.0/08\n2001:db8::/129",
        };
        String[] excludeLists = {
            "",
            "10.128.0.0/9",
            "::/0",
            "10.0.0.0/8\n192.168.0.0/16",
            "0.0.0.0/0\n::/0",
            "2001:db8::/32\nfc00::/7",
        };
        String[] excludedLists = {
            "",
            "com.a",
            "com.a\n \ncom.self\ncom.a\n com.b ",
            " com.c \ncom.proxy",
        };
        String[] selfs = {"com.self", "", "  "};
        String[] proxies = {"", "com.proxy", "com.self"};
        for (String routes : routeLists) {
            for (String excludes : excludeLists) {
                for (int flags = 0; flags < 32; flags++) {
                    boolean tunnelIpv6 = (flags & 1) != 0;
                    boolean bypassPrivate = (flags & 2) != 0;
                    boolean clat = (flags & 4) != 0;
                    boolean dnsOnly = (flags & 8) != 0;
                    boolean variant = (flags & 16) != 0;
                    String excluded = excludedLists[flags % excludedLists.length];
                    String self = selfs[flags % selfs.length];
                    String proxy = proxies[(flags / 2) % proxies.length];
                    String plan = native_.routePlan(
                        tunnelIpv6, routes, excludes, bypassPrivate, clat,
                        excluded, self, proxy, dnsOnly
                    );
                    System.out.println("plan " + flags + " " + plan);
                    if (variant) {
                        System.out.println("plan2 " + flags + " " + native_.routePlan(
                            !tunnelIpv6, routes, excludes, !bypassPrivate, !clat,
                            proxy, self, excluded, !dnsOnly
                        ));
                    }
                }
            }
        }
        System.out.println("defaults " + native_.startDefaults());
        System.out.println("nullstr " + native_.routePlan(false, null, "", false, false, "", "", "", false));
        System.out.println("nullself " + native_.routePlan(false, "", "", false, false, "", null, "", false));
    }
}
