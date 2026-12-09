package net.anei.cadpage.parsers.VT;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.anei.cadpage.parsers.MsgInfo.Data;
import net.anei.cadpage.parsers.dispatch.DispatchA71Parser;

public class VTWashingtonCountyBParser extends DispatchA71Parser {

  public VTWashingtonCountyBParser() {
    super("WASHINGTON COUNTY", "VT");
  }

  @Override
  public String getFilter() {
    return "@montpelier-vt.org,cfmascommchair@gmail.com";
  }

  @Override
  public Field getField(String name) {
    if (name.equals("INFO")) return new MyInfoField();
    return super.getField(name);
  }

  private static final Pattern INFO_ID_PTN = Pattern.compile("(?:CALL|Run) ?#: *(.*?) *// *(.*)");
  protected class MyInfoField extends BaseInfoField {
    @Override
    public void parse(String field, Data data) {
      Matcher match = INFO_ID_PTN.matcher(field);
      if (match.matches()) {
        data.strCallId = append(data.strCallId, "/", match.group(1));
        field = match.group(2);
      }
      super.parse(field, data);
    }

    @Override
    public String getFieldNames() {
      return "ID " + super.getFieldNames();
    }
  }
}
