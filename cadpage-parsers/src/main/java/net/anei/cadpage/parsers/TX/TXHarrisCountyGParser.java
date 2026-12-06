package net.anei.cadpage.parsers.TX;

import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.anei.cadpage.parsers.FieldProgramParser;
import net.anei.cadpage.parsers.MsgInfo.Data;

public class TXHarrisCountyGParser extends FieldProgramParser {

  public TXHarrisCountyGParser() {
    this("HARRIS COUNTY", "TX");
  }

  public TXHarrisCountyGParser(String defCity, String defState) {
    super(TXHarrisCountyParser.CITY_LIST, defCity, defState,
          "CAD#:ID! Call:CALL! UNIT ADDR:ADDRCITYST/S! INFO/N+");
    setupCities(MISSPELLED_CITIES);
    setupGpsLookupTable(GPS_LOOKUP_TABLE);
  }

  @Override
  public String getAliasCode() {
    return "TXHarrisCountyG";
  }

  @Override
  public String getFilter() {
    return "messaging@iamresponding.com,@dispatches.iamresponding.com";
  }

  private static final Pattern EXTRA_BRK_PTN = Pattern.compile("(ADDR:[^,;\n]+)\n([A-Z ]+,)");
  private static final Pattern INFO_BRK_PTN = Pattern.compile("\\s+NOTES::?(?:[A-Z]+- *\\d+: *)?");
  private static final Pattern DELIM = Pattern.compile("[;\n]");
  private static final Pattern INFO_BRK_PTN2 = Pattern.compile("\\s*\n\\s*");

  @Override
  protected boolean parseMsg(String body, Data data) {
    body = body.replace("\\\n", "\n");
    body = EXTRA_BRK_PTN.matcher(body).replaceFirst("$1 $2");
    String[] parts = INFO_BRK_PTN.split(body);
    if (!parseFields(DELIM.split(parts[0].replace("-LA PORTE", " LA PORTE")), data)) return false;
    for (int jj = 1; jj < parts.length; jj++) {
      String fld = parts[jj];
      fld = INFO_BRK_PTN2.matcher(fld).replaceAll("\n").trim();
      data.strSupp = append(data.strSupp, "\n", fld);
    }
    return true;
  }

  @Override
  public String getProgram() {
    return super.getProgram() + " INFO";
  }

  @Override
  public Field getField(String name) {
    if (name.equals("UNIT")) return new MyUnitField();
    if (name.equals("INFO")) return new MyInfoField();
    return super.getField(name);
  }

  private static final Pattern UNIT_PTN = Pattern.compile("Call Sign: *(\\S+)");

  private class MyUnitField extends UnitField {
    @Override
    public void parse(String field, Data data) {
      if (field.startsWith("UNIT:")) {
        field = field.replace(' ', ',').replace("UNIT:", "");
        super.parse(field, data);
      } else {
        Matcher match = UNIT_PTN.matcher(field);
        while (match.find()) {
          data.strUnit = append(data.strUnit, ",", match.group(1));
        }
      }
    }
  }

  private static final Pattern INFO_HDR_PTN = Pattern.compile("NOTES::[A-Z]+-\\d+: *");

  private class MyInfoField extends InfoField {
    @Override
    public void parse(String field, Data data) {
      Matcher match = INFO_HDR_PTN.matcher(field);
      if (match.lookingAt()) field = field.substring(match.end());
      for (String line : field.split("\n")) {
        line = line.trim();
        super.parse(line, data);
      }
    }
  }

  private static final Pattern I45_PTN = Pattern.compile("\\bIH? ?45(?: FWY)?\\b");
  @Override
  public String adjustMapAddress(String addr) {
    return I45_PTN.matcher(addr).replaceAll("GULF FWY");
  }

  private static final Properties MISSPELLED_CITIES = buildCodeTable(new String[] {
      "BAYCLIFF",   "BACLIFF"
  });

  private static final Properties GPS_LOOKUP_TABLE = buildCodeTable(new String[] {
      "2805 OAK PARK DR",                     "+29.464610,-95.052580"
  });
}
