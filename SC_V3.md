1. Please remove 'Realized Return and Investor Setup' from 'Smallcase Entry and Report'
2. please move the buttons New Smallcase, Add Row, Save Changes, Refresh and Export Excel after Entry Grid.
3. After Entry Grid, there are comments like 'Dates: DD/MM/YYYY. Amounts: Indian thousands separators. Yellow rows have unsaved changes. Actual Cost and Current Investment are read-only. Type Rebalance and Dividend do not use Name. Type Dividend uses only Invst. Date and Amount.' please remove it, its not needed at all.
4. The error warning is showing on top when date or required filed is not filled and client/user submit the button like 'Row 7: Investment date is required when Amount is more than zero', better put this error message on the buttom of the Entry Grid also put the mouse cursor to the missing or mandatory field so as user can enter its data.
5. Modify the smallcase navigation tree like below
   'Smallcase' -> 'Smallcase Setup'
   'Smallcase' -> 'Smallcase - Entry & Report'
6. Remove the 'View Smallcase' under 'Smallcase' as its of no use.
7. Add Smallcase is the setup screen for Small case which will have below fileds now, later it will be enhance
    1. Text field for Smallcase scheme name.
    2. Text field for Smallcase providing Company name.
    3. Text field for Invester Name (Name) who will be invested on the smallcase., a smallcase can have multiple invester like Raj, Anju or someone new can be enter in future, hence design it accordingly.
    4. Text field Broker Name.(broker name like Groww, Zerodha etc who actually holds the shares fro smallcase)
    5. Text field for Demat account number(its optional)
    6. Multiline Text field for Notes.
    7. Submit Button to save the smallcase scheme into database.
8. Modification to 'Smallcase - Entry & Report' page as below
   a. Add a dropdown next to 'Smallcase Entry and Report' on top of the page and the drop-down values should be from already configured Smallcase in above step 7, the value is Smallcase scheme names.
   b. Remove 'Smallcase', 'As-of date' and 'Investor' from the page as its not required, its configured in Smallcase Setup page.
   c. The page should start on very top with 'Smallcase Entry and Report' and next to it the Drop-down for Smallcase scheme names. Then Scheme Header attribute, Entry Grid and Investment Summary by Investor.
   d. the 'Totals' section is not required in the page as it already captured in top of the Entry Grid also in 'Investment Summary by Investor' section.
   d. The Entry Grid 'Name' should be from Smallcase schemes invester name which were already configured during smallcase scheme configuration.
   e. The Type in Entry Grid, better manage it through constant java file or Enum values. follow better design practice for it or easy manage in future.
   f. remove 'Realized Return and Investor Setup' in the bottom of the page as its of no use.
   g. only invester whose investment is greater than zero should be in 'Investment Summary by Investor' section for summary reporting. Note- the smallcase scheme might have multiple invester but not necessarily all are investing. so in the report who have invested in entry grid  thoses summary will display here. i.e. only names in entry grid those will be summarized in summary section.
10. Follow best design and workflow practice for this work handling.