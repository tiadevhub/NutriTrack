package service;

import java.util.ArrayList;

/** Outcome of a CSV import: how many rows were saved and why the others were skipped. */
public class ImportResult {
    public int imported = 0;
    public int skipped = 0;
    public ArrayList<String> errors = new ArrayList<>();
}
