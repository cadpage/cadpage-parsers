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
  protected boolean parseMsg(String subject, String body, Data data) {
    body = body.replace('\u2028', '\n');
    return super.parseMsg(subject, body, data);
  }

  @Override
  public Field getField(String name) {
    if (name.equals("INFO")) return new MyInfoField();
    return super.getField(name);
  }

  private static final Pattern INFO_ID_PTN = Pattern.compile("(?:CALL|Run) ?#:.*");
  protected class MyInfoField extends BaseInfoField {
    @Override
    public void parse(String field, Data data) {
      Matcher match = INFO_ID_PTN.matcher(field);
      if (match.matches()) return;
      super.parse(field, data);
    }

    @Override
    public String getFieldNames() {
      return "ID " + super.getFieldNames();
    }
  }
}
