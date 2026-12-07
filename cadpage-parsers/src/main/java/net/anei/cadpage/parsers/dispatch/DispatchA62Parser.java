package net.anei.cadpage.parsers.dispatch;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.anei.cadpage.parsers.FieldProgramParser;
import net.anei.cadpage.parsers.MsgInfo.Data;

public class DispatchA62Parser extends FieldProgramParser {

  public DispatchA62Parser(String defCity, String defState) {
    super(defCity, defState,
          "CALLTYPE:CALL! INCIDENT:ID! COMMONNAME:PLACE! HOUSE:ADDR1! STREET:ADDR2! APT/CROSSSTREET:APT! CITY:CITY! STATE:ST! ZIP:SKIP! CALLER:NAME! CALLBACK#:PHONE! EXT:EMPTY! NARRATIVE:INFO! INFO/CS+ CADNOTES:INFO/N! INFO/CS+");
  }

  protected boolean parseMsg(String body, Data data) {
    return parseFields(body.split(","), data);
  }

  @Override
  public Field getField(String name) {
    if (name.equals("ADDR1")) return new MyAddressField(1);
    if (name.equals("ADDR2")) return new MyAddressField(2);
    if (name.equals("APT")) return new MyAptField();
    return super.getField(name);
  }

  private class MyAddressField extends AddressField {

    private int type;

    public MyAddressField(int type) {
      this.type = type;
    }

    @Override
    public void parse(String field, Data data) {
     if (type == 1) {
       data.strAddress = field;
     }
     else {
       field = append(data.strAddress, " ", field);
       data.strAddress = "";
       super.parse(field, data);
     }
    }
  }

  private static final Pattern APT_PTN = Pattern.compile("\\d+[A-Z]?|(?:APT|LOT|ROOM|RM) *(.*)", Pattern.CASE_INSENSITIVE);
  private class MyAptField extends Field {
    @Override
    public void parse(String field, Data data) {
      Matcher match = APT_PTN.matcher(field);
      if (match.matches()) {
        String apt = match.group(1);
        if (apt == null) apt = field;
        data.strApt = append(data.strApt, "-", apt);
      } else {
        data.strPlace = append(data.strPlace, " - ", field);
      }
    }

    @Override
    public String getFieldNames() {
      return "APT PLACE";
    }
  }
}
