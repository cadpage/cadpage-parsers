package net.anei.cadpage.parsers.TX;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.anei.cadpage.parsers.FieldProgramParser;
import net.anei.cadpage.parsers.MsgInfo.Data;

public class TXBurnetCountyBParser extends FieldProgramParser {

  public TXBurnetCountyBParser() {
    this("BURNET COUNTY", "TX");
  }

  public TXBurnetCountyBParser(String defCity, String defState) {
    super(defCity, defState,
          "ID SRC CALL ADDR UNIT! CH DATETIME INFO/N+ END");
  }

  @Override
  public String getFilter() {
    return "@marblefallstx.gov";
  }

  @Override
  public String getAliasCode() {
    return "TXBurnetCountyB";
  }

  @Override
  protected boolean parseMsg(String subject, String body, Data data) {
    if (!subject.equals("INCIDENT INFO")) return false;
    int pt = body.indexOf("\nSent by Flex");
    if (pt >= 0) body = body.substring(0,pt).trim();
    return parseFields(body.split("\n"), data);
  }

  @Override
  public Field getField(String name) {
    if (name.equals("ID")) return new IdField("C\\d+", true);
    if (name.equals("SRC")) return new SourceField("[A-Z]{4}", true);
    if (name.equals("ADDR")) return new MyAddressField();
    if (name.equals("DATETIME")) return new MyDateTimeField();
    return super.getField(name);
  }

  private static final Pattern ADDR_APT_PTN = Pattern.compile("(?:APT|RM|ROOM|LOT|UNIT)[ #]+(.*)|[ #]*([A-Z]?\\d+[A-Z]?|[A-Z])", Pattern.CASE_INSENSITIVE);
  private class MyAddressField extends AddressCityField {
    @Override
    public void parse(String field, Data data) {
      for (String part : field.split(";")) {
        part = part.trim();
        if (data.strAddress.isEmpty()) {
          parseAddress(part.replace("  ", " & "), data);
        } else if (part.equals("BLK")) {
          data.strAddress = append(data.strAddress, " ", part);
        } else {
          Matcher match = ADDR_APT_PTN.matcher(part);
          if (match.matches()) {
            String apt = match.group(1);
            if (apt == null) apt = match.group(2);
            data.strApt = append(data.strApt, "-", apt);
          } else {
            data.strPlace = append(data.strPlace, " - ", part);
          }
        }
      }
    }

    @Override
    public String getFieldNames() {
      return "ADDR PLACE APT";
    }
  }

  private static final Pattern DATE_TIME_PTN = Pattern.compile("(\\d\\d/)(\\d\\d/)(\\d\\d) +(\\d\\d:\\d\\d:\\d\\d)(?: .*)?:");
  private class MyDateTimeField extends DateTimeField {
    @Override
    public void parse(String field, Data data) {
      Matcher match = DATE_TIME_PTN.matcher(field);
      if (!match.matches()) abort();
      data.strDate = match.group(2)+match.group(1)+match.group(3);
      data.strTime = match.group(4);
    }
  }

  private static final Pattern RR_PTN = Pattern.compile("\\bRR\\b", Pattern.CASE_INSENSITIVE);

  @Override
  public String adjustMapAddress(String addr) {
    return RR_PTN.matcher(addr).replaceAll("RANCH RD");
  }
}
