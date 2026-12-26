package net.anei.cadpage.parsers.ID;

import net.anei.cadpage.parsers.FieldProgramParser;
import net.anei.cadpage.parsers.MsgInfo.Data;

public class IDAdaCountyParser extends FieldProgramParser {

  public IDAdaCountyParser() {
    super("ADA COUNTY", "ID",
        "CALL:CALL! ADDR:ADDR! CITY:CITY! X:X? MAPSCO:MAP? UNIT:UNIT! PRI:PRI! ID:ID! DATE:DATE! TIME:TIME! NATURE:CALL2/SDS? CH:CH? GPS:GPS? MAPLINK:SKIP! AUDIO:URL! INFO:INFO/N+ END");
  }

  @Override
  public String getFilter() {
    return "probablytaylors@gmail.com";
  }

  @Override
  protected boolean parseMsg(String body, Data data) {
    int pt = body.indexOf("\n\n");
    if (pt >= 0) body = body.substring(0,pt).trim();
    return parseFields(body.split("\n"), data);
  }

  @Override
  public Field getField(String name) {
    if (name.equals("DATE")) return new DateField("\\d\\d?/\\d\\d?/\\d{4}", true);
    if (name.equals("TIME")) return new TimeField("\\d\\d:\\d\\d:\\d\\d", true);
    if (name.equals("CALL2")) return new MyCall2Field();
    return super.getField(name);
  }

  private class MyCall2Field extends CallField {
    @Override
    public void parse(String field, Data data) {
      if (data.strCall.contains(field)) return;
      super.parse(field, data);
    }
  }
}
