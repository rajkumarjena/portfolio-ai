package com.artech.portfolio.client.util;

import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.client.entity.ClientFamilyMember;

import java.util.LinkedHashMap;
import java.util.Map;

/** SHARE_V4 #1/#3: the investor choices = the client plus their family members. */
public final class FamilyClients {

    private FamilyClients() {
    }

    public static Map<Long, Client> options(Client me) {
        Map<Long, Client> map = new LinkedHashMap<>();
        if (me == null || me.getId() == null) {
            return map;
        }
        map.put(me.getId(), me);
        if (me.getFamilyMembers() != null) {
            for (ClientFamilyMember link : me.getFamilyMembers()) {
                Client member = link == null ? null : link.getMember();
                if (member != null && member.getId() != null) {
                    map.putIfAbsent(member.getId(), member);
                }
            }
        }
        return map;
    }

    public static Client require(Map<Long, Client> family, Long clientId) {
        if (clientId == null) {
            throw new IllegalArgumentException("Investor Name is missing or not entered");
        }
        Client client = family.get(clientId);
        if (client == null) {
            throw new IllegalArgumentException("Select an investor from your family members");
        }
        return client;
    }

    public static String name(Map<Long, Client> family, Long clientId, String fallback) {
        Client client = clientId == null ? null : family.get(clientId);
        String name = client == null ? null : client.getName();
        if (name != null && !name.isBlank()) {
            return name;
        }
        if (fallback != null && !fallback.isBlank()) {
            return fallback;
        }
        return "Unassigned";
    }
}
