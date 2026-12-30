package net.anei.cadpage.parsers.MO;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.anei.cadpage.parsers.HtmlProgramParser;
import net.anei.cadpage.parsers.MsgInfo.Data;

public class MOGreeneCountyCParser extends HtmlProgramParser {

  public MOGreeneCountyCParser() {
    super("GREENE COUNTY", "MO",
          "Call:CALL/SDS! Address:ADDRCITYST! Coordinates:GPS! Address_Comment:COMMENT! Resource:MAP! Response:PRI! Notes:INFO! INFO/N+");
  }

  @Override
  public String getFilter() {
    return "sa@logis.dk";
  }

  @Override
  public int getMapFlags() {
    return MAP_FLG_PREFER_GPS;
  }

  private String saveAddress;

  @Override
  protected boolean parseHtmlMsg(String subject, String body, Data data) {
    data.strCall = subject;
    saveAddress = "";
    return super.parseHtmlMsg(subject, body, data);
  }

  @Override
  public Field getField(String name) {
    if (name.equals("ADDRCITYST")) return new MyAddressCityStateField();
    if (name.equals("COMMENT")) return new MyCommentField();
    return super.getField(name);
  }

  private static final Pattern ADDR_APT_PTN = Pattern.compile("(.*?)\\(.*\\) *(.*)");
  private static final Pattern ZIP_CITY_PTN = Pattern.compile("\\d{5}(?:-\\d{4})? +(.*)");
  private static final Pattern APT_PTN = Pattern.compile("(?:APT|ROOM|LOT|UNIT) +#?(.*)|#?(\\d{1,4}[A-Z]?|[A-Z])", Pattern.CASE_INSENSITIVE);
  private class MyAddressCityStateField extends AddressCityStateField {
    @Override
    public void parse(String field, Data data) {
      saveAddress = field;

      String place = "";
      Matcher match = ADDR_APT_PTN.matcher(field);
      if (match.matches()) {
        field = match.group(1).trim();
        place =  match.group(2);
      }

      super.parse(field, data);

      match = ZIP_CITY_PTN.matcher(data.strCity);
      if (match.matches()) data.strCity = match.group(1);

      if (!place.isEmpty()) {
        match = APT_PTN.matcher(place);
        if (match.matches()) {
          String apt = match.group(1);
          if (apt == null) apt = match.group(2);
          data.strApt = append(data.strApt, "-", apt);
        } else {
          data.strPlace = place;
        }
      }
    }

    @Override
    public String getFieldNames() {
      return "ADDR CITY ST PLACE APT";
    }
  }

  private class MyCommentField extends PlaceField {
    @Override
    public void parse(String field, Data data) {
      if (field.equals(saveAddress)) return;
      super.parse(field, data);
    }
  }
}
