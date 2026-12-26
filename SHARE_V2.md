Modification in 'My Share Holdings' page.

1. ISIN need to to be 12 character, but it should be unique, not null or not empty value for new stock row.
2. Current Balance, Pledge balance can be positive integer and  AVG Buy Price, Closing Price can be integer or decimal only both for new stock row as well as existing stock row.
3. Its better merge functionality for ''Add New Stock' and 'Save Changes' to 'Save Changes'. No need of two submit button. keep only 'Save Changes' button and rename it to 'Add and Save Changes'
4.  When user click the 'Add and Save Changes' button, alread inserted records, modified reccords in grid as well as new record should be inserted into grid as well as into backend database. Any error or validation failes it should show like how its showing now when click 'Add New Stock' as example for already inserted record 'A stock with this ISIN is already in the grid'
5. Once stock soldout the Current Balance would be 0, but the 'My Share Holding' default to show records whose current balance is greater than 0.
6.  Add a filter text box right next to 'My Share Holdings' and a check button called 'Include Zero Balance Stock' in same row, so when user type minimum 3 character in the filter box (either isin or ISIN Discriptio), all the stock names having character in search box should be displayed in 'My share holding grid'. Also if user clicked 'Include Zero Balance Stock' check box, all stocks including zero balance should be displayed in My Share Holding Grid. Filter will be applied on top of all the records in the Grid irrespective of zero or non zero balance stock in the grid. i.e filter will be applied on all the records in the grid to be filtered.

Changes to 'Import Share Price' Page
A.  When user entered valid DP ID and Client ID, and choosen the file to be uploaded, please add a processing bar right below the Import Button with % of processing to show up in it so as to make user comfortable as import is going on ans system is processing.
B. If the given DP id and Client id combination not found in imported report then give a message that no data found for the given DP ID or Client ID in Import file(file name).
C. Add two more button in 'Import Share Price' page after the 'Import Entry Grid' called 'Accept All' and 'Reject All'
D. When user clicked the 'Accept ALL' button in 'Import Entry Grid', all the records in the 'Import Entry Grid' are accepted and those should be moved to 'My Share Holdings' grid as per earlier process also all records should be deleted from the 'Import Entry Grid' grid.
E. When user clicked 'Reject All', all records should be deleted from the 'Import Entry Grid' as per earlier process.
F. Earlier Process means, earlier we were handling record by record, but for Accept All and Reject All, all records from 'Import Entry Grid' will be handled all at once.
G. Same field validation rules applies for 'Import Entry Grid'  i.e.  Current Balance, Pledge balance can be positive integer and Closing Price can be integer or decimal only.