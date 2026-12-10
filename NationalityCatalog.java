package com.x.keeyx.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** Nationality IDs and game codes from the original KeeyX editor. */
public final class NationalityCatalog {
    private NationalityCatalog() {}
    public static final class Country {
        public final int id;
        public final String name, code;
        Country(int id, String name, String code) { this.id=id; this.name=name; this.code=code; }
    }
    private static final Object[][] DATA = {
        {144, "Argentina", "ARG"},
        {145, "Bolivia", "BOL"},
        {146, "Brasil", "BRA"},
        {147, "Chile", "CHI"},
        {148, "Kolombia", "COL"},
        {149, "Ekuador", "ECU"},
        {150, "Paraguay", "PAR"},
        {151, "Peru", "PER"},
        {152, "Uruguay", "URU"},
        {153, "Venezuela", "VEN"},
        {197, "Belgia", "BEL"},
        {198, "Bosnia & Herzegovina", "BIH"},
        {199, "Bulgaria", "BUL"},
        {200, "Kroasia", "CRO"},
        {201, "Siprus", "CYP"},
        {202, "Ceko", "CZE"},
        {203, "Denmark", "DEN"},
        {204, "Inggris", "ENG"},
        {205, "Estonia", "EST"},
        {206, "Kepulauan Faroe", "FRO"},
        {207, "Finlandia", "FIN"},
        {208, "Prancis", "FRA"},
        {209, "Georgia", "GEO"},
        {210, "Jerman", "GER"},
        {211, "Gibraltar", "GIB"},
        {212, "Yunani", "GRE"},
        {213, "Hungaria", "HUN"},
        {214, "Islandia", "ISL"},
        {215, "Italia", "ITA"},
        {216, "Latvia", "LVA"},
        {217, "Liechtenstein", "LIE"},
        {218, "Lituania", "LTU"},
        {219, "Luksemburg", "LUX"},
        {220, "Makedonia Utara", "MKD"},
        {221, "Malta", "MLT"},
        {222, "Moldova", "MDA"},
        {223, "Montenegro", "MNE"},
        {224, "Belanda", "NED"},
        {225, "Irlandia Utara", "NIR"},
        {226, "Norwegia", "NOR"},
        {227, "Polandia", "POL"},
        {228, "Portugal", "POR"},
        {229, "Irlandia", "IRL"},
        {230, "Rumania", "ROM"},
        {231, "Rusia", "RUS"},
        {232, "Skotlandia", "SCO"},
        {233, "Serbia", "SBA"},
        {234, "Slovakia", "SVK"},
        {235, "Slovenia", "SVN"},
        {236, "Spanyol", "ESP"},
        {237, "Swedia", "SWE"},
        {238, "Swiss", "SUI"},
        {239, "Turki", "TUR"},
        {240, "Ukraina", "UKR"},
        {241, "Wales", "WAL"}
    };
    private static final Map<Integer,Country> BY_ID = new LinkedHashMap<>();
    static { for (Object[] r : DATA) BY_ID.put((Integer)r[0], new Country((Integer)r[0], (String)r[1], (String)r[2])); }
    public static Country[] all() { return BY_ID.values().toArray(new Country[0]); }
    public static Country get(int id) { return BY_ID.get(id); }
}
