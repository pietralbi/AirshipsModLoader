# The caller supplies Get-SetupPlan and Invoke-Installation. Recheck before writing.
function Show-Setup {
    Add-Type -AssemblyName System.Windows.Forms
    Add-Type -AssemblyName System.Drawing
    [Windows.Forms.Application]::EnableVisualStyles()
    $window=[Windows.Forms.Form]::new()
    $window.Text="$product Setup"
    $window.StartPosition='CenterScreen'
    $window.FormBorderStyle='FixedDialog'
    $window.MaximizeBox=$false
    $window.MinimizeBox=$false
    $window.AutoScaleMode='Dpi'
    $window.Font=[Drawing.Font]::new('Segoe UI',10)
    $window.ClientSize=[Drawing.Size]::new(600,370)
    $window.BackColor=[Drawing.Color]::White
    function Add-Control($type,$x,$y,$w,$h,$caption) {
        $c=New-Object "System.Windows.Forms.$type"
        $c.SetBounds($x,$y,$w,$h)
        $c.Text=$caption
        $window.Controls.Add($c)
        $c
    }
    $heading=Add-Control Label 0 0 600 72 "    $product   $release"
    $heading.TextAlign='MiddleLeft'
    $heading.Font=[Drawing.Font]::new('Segoe UI',16,[Drawing.FontStyle]::Bold)
    $heading.ForeColor=[Drawing.Color]::White
    $heading.BackColor=[Drawing.ColorTranslator]::FromHtml('#193047')
    $status=Add-Control Label 26 92 550 34 ''
    $status.Font=[Drawing.Font]::new('Segoe UI',13,[Drawing.FontStyle]::Bold)
    $body=Add-Control Label 27 136 544 100 ''
    $pathLabel=Add-Control TextBox 28 240 544 52 ''
    $pathLabel.Multiline=$true
    $pathLabel.ReadOnly=$true
    $pathLabel.Text=$gamePath
    $pathLabel.TabStop=$false
    $link=Add-Control LinkLabel 26 318 220 32 'Get Airships Mod Loader'
    $link.Add_Click({Start-Process 'https://github.com/pietralbi/AirshipsModLoader/releases/latest'})
    $go=Add-Control Button 252 309 200 42 ''
    $go.FlatStyle='Flat'
    $go.BackColor=[Drawing.ColorTranslator]::FromHtml('#006D70')
    $go.ForeColor=[Drawing.Color]::White
    $cancel=Add-Control Button 462 309 110 42 'Cancel'
    $cancel.DialogResult='Cancel'
    $window.CancelButton=$cancel
    function Update-View {
        try {
            $plan=Get-SetupPlan
            $status.Text=$plan.Title
            $body.Text=$plan.Detail
            $go.Text=$plan.Button
            $go.Tag=$plan
            $link.Visible=$plan.Blocked -and $product -eq 'Module Grid'
            $status.ForeColor=if ($plan.Blocked) { [Drawing.Color]::Firebrick } else { $heading.BackColor }
        } catch {
            $status.Text='Setup cannot continue'
            $body.Text=$_.Exception.Message
            $go.Text='Check again'
            $go.Tag=@{Blocked=$true}
        }
    }
    $go.Add_Click({
        if ($go.Tag -eq 'done') {
            try { & "$gamePath\AML.cmd" -Action Manage; $window.Close() }
            catch { $body.Text=$_.Exception.Message }
            return
        }
        try {
            $before=$go.Tag
            Update-View
            if ($before.Blocked -or $go.Tag.Blocked -or $before.Title -ne $go.Tag.Title -or $before.Button -ne $go.Tag.Button) { return }
            $go.Enabled=$false
            $cancel.Enabled=$false
            $window.UseWaitCursor=$true
            Invoke-Installation
            $status.Text='Setup complete'
            $body.Text=$go.Tag.Finish
            $go.Tag='done'
            $go.Text='Open Mod Manager'
            $cancel.Text='Finish'
            $window.AcceptButton=$cancel
            $null=$cancel.Focus()
        } catch {
            [void][Windows.Forms.MessageBox]::Show($window,$_.Exception.Message,'Installation failed','OK','Error')
            Update-View
        } finally {
            $window.UseWaitCursor=$false
            $go.Enabled=$true
            $cancel.Enabled=$true
        }
    })
    Update-View
    try { [void]$window.ShowDialog() } finally { $window.Dispose() }
}
