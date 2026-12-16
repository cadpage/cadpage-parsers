package net.anei.cadpage.parsers.KY;

import net.anei.cadpage.parsers.dispatch.DispatchA24Parser;

public class KYMetcalfeCountyBParser extends DispatchA24Parser {

  public KYMetcalfeCountyBParser() {
    super("METCALFE COUNTY", "KY");
  }

  @Override
  public String getFilter() {
    return "paging@10-8systems.com";
  }
}
